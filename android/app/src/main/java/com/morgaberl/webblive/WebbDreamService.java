package com.morgaberl.webblive;

import android.service.dreams.DreamService;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URL;
import java.net.HttpURLConnection;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WebbDreamService extends DreamService {

    private static final String CATALOG =
        "https://raw.githubusercontent.com/Morgaberl/webb-live/main/wallpapers.json";

    private final Handler handler =
        new Handler(Looper.getMainLooper());

    private ExecutorService executor, weatherExecutor;
    private FrameLayout root;
    private ImageView image, nextImage;
    private boolean firstPhoto = true;
    private TextView clock, date, temperature, city;
    private TextView title, credits, publication;

    private JSONArray catalog;
    private final Random random = new Random();

    private volatile boolean running = false;

    private double latitude = 40.0704;
    private double longitude = -2.1374;
    private String cityName = "Cuenca";

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();

        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);

        root.addView(image, new FrameLayout.LayoutParams(
            -1, -1
        ));

        nextImage = new ImageView(this);
        nextImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        nextImage.setAlpha(0f);

        root.addView(nextImage, new FrameLayout.LayoutParams(
            -1, -1
        ));

        LinearLayout topLeft = group();
        clock = text(58);
        date = text(17);

        topLeft.addView(clock);
        topLeft.addView(date);

        place(topLeft, Gravity.TOP | Gravity.LEFT);

        LinearLayout topRight = group();
        topRight.setGravity(Gravity.RIGHT);

        temperature = text(44);
        city = text(17);

        temperature.setText("--°");
        city.setText(cityName);

        topRight.addView(temperature);
        topRight.addView(city);

        place(topRight, Gravity.TOP | Gravity.RIGHT);

        LinearLayout bottomLeft = group();

        title = text(25);
        publication = text(16);
        credits = text(13);

        bottomLeft.addView(title);
        bottomLeft.addView(publication);
        bottomLeft.addView(credits);

        place(bottomLeft, Gravity.BOTTOM | Gravity.LEFT);

        TextView signature = text(12);
        signature.setText("W E B B   L I V E");

        place(signature, Gravity.BOTTOM | Gravity.RIGHT);

        setContentView(root);
    }

    private LinearLayout group() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(float size) {
        TextView view = new TextView(this);
        view.setTextColor(Color.WHITE);
        view.setTextSize(size);
        view.setTypeface(
            Typeface.create("sans-serif-light", Typeface.NORMAL)
        );
        view.setShadowLayer(5, 1, 2, Color.BLACK);
        view.setMaxWidth(
            getResources().getDisplayMetrics().widthPixels * 2 / 3
        );
        return view;
    }

    private void place(android.view.View view, int gravity) {
        FrameLayout.LayoutParams params =
            new FrameLayout.LayoutParams(-2, -2, gravity);

        int margin = (int) (
            28 * getResources().getDisplayMetrics().density
        );

        params.setMargins(margin, margin, margin, margin);
        root.addView(view, params);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();

        running = true;
        firstPhoto = true;
        executor = Executors.newSingleThreadExecutor();
        weatherExecutor = Executors.newSingleThreadExecutor();

        handler.post(clockTask);
        handler.post(photoTask);
        handler.post(weatherTask);
    }

    private final Runnable clockTask = new Runnable() {
        @Override
        public void run() {
            if (!running) return;

            Date now = new Date();

            clock.setText(new SimpleDateFormat(
                "HH:mm", Locale.getDefault()
            ).format(now));

            date.setText(new SimpleDateFormat(
                "EEEE, d 'de' MMMM",
                new Locale("es", "ES")
            ).format(now));

            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable photoTask = new Runnable() {
        @Override
        public void run() {
            if (!running) return;

            executor.execute(() -> {
                try {
                    if (catalog == null) {
                        catalog = new JSONArray(fetch(CATALOG));
                    }

                    JSONObject item = catalog.getJSONObject(
                        random.nextInt(catalog.length())
                    );

                    String url = item.getString("url_img");
                    String name = item.optString("title");
                    String author = item.optString("author");
                    String published = formatPublication(item.optString("published"));

                    Bitmap bitmap = downloadImage(url);

                    if (bitmap == null) return;

                    handler.post(() -> {
                        if (!running) return;

                        if (firstPhoto) {
                            image.setImageBitmap(bitmap);
                            image.setAlpha(1f);
                            title.setText(name);
                            publication.setText(published);
                            credits.setText(author);
                            firstPhoto = false;
                            return;
                        }

                        nextImage.setImageBitmap(bitmap);
                        nextImage.setAlpha(0f);

                        nextImage.animate()
                            .alpha(1f)
                            .setDuration(3000)
                            .withEndAction(() -> {
                                if (!running) return;

                                image.setImageBitmap(bitmap);
                                image.setAlpha(1f);

                                nextImage.setAlpha(0f);
                                nextImage.setImageDrawable(null);

                                title.setText(name);
                                publication.setText(published);
                                credits.setText(author);
                            }).start();
                    });

                } catch (Exception e) {
                    android.util.Log.e("WebbLive", "Photo error", e);
                }
            });

            handler.postDelayed(this, 60000);
        }
    };

    private final Runnable weatherTask = new Runnable() {
        @Override
        public void run() {
            if (!running) return;

            weatherExecutor.execute(() -> {
                try {
                    String url =
                        "https://api.open-meteo.com/v1/forecast"
                        + "?latitude=" + latitude
                        + "&longitude=" + longitude
                        + "&current=temperature_2m,weather_code,is_day";

                    JSONObject weather = new JSONObject(fetch(url));

                    double value = weather
                        .getJSONObject("current")
                        .getDouble("temperature_2m");

                    JSONObject current = weather.getJSONObject("current");
                    int code = current.optInt("weather_code", -1);
                    boolean day = current.optInt("is_day", 1) == 1;
                    String symbol = weatherSymbol(code, day);

                    handler.post(() -> {
                        if (!running) return;
                        temperature.setText(
                            symbol + "  " + Math.round(value) + "°"
                        );
                        city.setText(cityName);
                    });

                } catch (Exception e) {
                    android.util.Log.e("WebbLive", "Weather error", e);
                }
            });

            handler.postDelayed(this, 900000);
        }
    };



    private String weatherSymbol(int code, boolean day) {
        if (code == 0) return day ? "☀︎" : "☾";
        if (code == 1 || code == 2) return "⛅︎";
        if (code == 3) return "☁︎";
        if (code == 45 || code == 48) return "≋";
        if (code >= 95) return "ϟ";
        if ((code >= 71 && code <= 77) ||
            code == 85 || code == 86) return "❄︎";
        if (code >= 51 && code <= 82) return "☂︎";
        return "";
    }

    private String formatPublication(String value) {
        if (value == null || value.isEmpty()) return "";

        try {
            SimpleDateFormat input = new SimpleDateFormat(
                "yyyy-MM-dd", Locale.US
            );
            input.setLenient(false);

            Date published = input.parse(value);

            return "Publicada el " + new SimpleDateFormat(
                "d 'de' MMMM 'de' yyyy",
                new Locale("es", "ES")
            ).format(published);

        } catch (Exception e) {
            return "";
        }
    }

    private HttpURLConnection connect(String address)
        throws Exception {

        HttpURLConnection connection =
            (HttpURLConnection) new URL(address).openConnection();

        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty(
            "User-Agent", "WebbLiveTV/1.0"
        );

        return connection;
    }

    private String fetch(String address) throws Exception {
        HttpURLConnection connection = connect(address);

        try (InputStream input = connection.getInputStream();
             ByteArrayOutputStream output =
                 new ByteArrayOutputStream()) {

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            return output.toString("UTF-8");

        } finally {
            connection.disconnect();
        }
    }


    private Bitmap downloadImage(String address)
        throws Exception {

        HttpURLConnection connection = connect(address);

        try (InputStream input = connection.getInputStream();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[16384];
            int count;

            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > 32 * 1024 * 1024) {
                    throw new java.io.IOException("Image too large");
                }
                output.write(buffer, 0, count);
            }

            byte[] data = output.toByteArray();

            BitmapFactory.Options options =
                new BitmapFactory.Options();

            options.inJustDecodeBounds = true;

            BitmapFactory.decodeByteArray(
                data, 0, data.length, options
            );

            if (options.outWidth <= 0 || options.outHeight <= 0) {
                return null;
            }

            int sample = 1;

            while (
                options.outWidth / sample > 3840 ||
                options.outHeight / sample > 3840
            ) {
                sample *= 2;
            }

            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;

            return BitmapFactory.decodeByteArray(
                data, 0, data.length, options
            );

        } finally {
            connection.disconnect();
        }
    }

    @Override
    public void onDreamingStopped() {
        running = false;
        handler.removeCallbacksAndMessages(null);

        if (image != null) image.animate().cancel();
        if (nextImage != null) nextImage.animate().cancel();

        if (executor != null) executor.shutdownNow();
        if (weatherExecutor != null) weatherExecutor.shutdownNow();

        super.onDreamingStopped();
    }
}
