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

    private ExecutorService executor;
    private FrameLayout root;
    private ImageView image;
    private TextView clock, date, temperature, city;
    private TextView title, credits;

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
        credits = text(13);

        bottomLeft.addView(title);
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
        executor = Executors.newSingleThreadExecutor();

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

                    Bitmap bitmap = downloadImage(url);

                    if (bitmap == null) return;

                    handler.post(() -> {
                        if (!running) return;

                        image.animate().alpha(0f)
                            .setDuration(1000)
                            .withEndAction(() -> {
                                if (!running) return;

                                image.setImageBitmap(bitmap);
                                title.setText(name);
                                credits.setText(author);

                                image.animate().alpha(1f)
                                    .setDuration(1000)
                                    .start();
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

            executor.execute(() -> {
                try {
                    JSONObject location = new JSONObject(
                        fetch("https://ipapi.co/json/")
                    );

                    latitude = location.optDouble(
                        "latitude", latitude
                    );

                    longitude = location.optDouble(
                        "longitude", longitude
                    );

                    cityName = location.optString(
                        "city", cityName
                    );

                } catch (Exception ignored) {
                }

                try {
                    String url =
                        "https://api.open-meteo.com/v1/forecast"
                        + "?latitude=" + latitude
                        + "&longitude=" + longitude
                        + "&current=temperature_2m";

                    JSONObject weather = new JSONObject(fetch(url));

                    double value = weather
                        .getJSONObject("current")
                        .getDouble("temperature_2m");

                    handler.post(() -> {
                        if (!running) return;
                        temperature.setText(
                            Math.round(value) + "°"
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

        try (InputStream input = connection.getInputStream()) {
            BitmapFactory.Options options =
                new BitmapFactory.Options();

            options.inPreferredConfig = Bitmap.Config.RGB_565;

            return BitmapFactory.decodeStream(input, null, options);

        } finally {
            connection.disconnect();
        }
    }

    @Override
    public void onDreamingStopped() {
        running = false;
        handler.removeCallbacksAndMessages(null);

        if (image != null) image.animate().cancel();

        if (executor != null) executor.shutdownNow();

        super.onDreamingStopped();
    }
}
