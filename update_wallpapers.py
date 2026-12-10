
import json
import re
from html import unescape
from datetime import datetime
from urllib.request import Request, urlopen
from urllib.parse import urljoin
from html.parser import HTMLParser

BASE = "https://esawebb.org"
CATEGORIES = ["galaxies", "nebulae", "stars", "solarsystem"]

def fetch(url):
    request = Request(url, headers={"User-Agent": "WebbLive/1.0"})
    with urlopen(request, timeout=30) as response:
        return response.read().decode("utf-8")

class PageParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links = []
        self.meta = {}

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "a" and "href" in attrs:
            self.links.append(attrs["href"])
        if tag == "meta":
            key = attrs.get("property") or attrs.get("name")
            if key:
                self.meta[key] = attrs.get("content", "")

def parse(url):
    parser = PageParser()
    parser.feed(fetch(url))
    return parser


def clean_html(value):
    value = re.sub(r"<br\s*/?>", " ", value, flags=re.I)
    value = re.sub(r"<[^>]+>", "", value)
    return " ".join(unescape(value).split())

def extract_metadata(html):
    credit = re.search(
        r'<div\b[^>]*class="credit"[^>]*>(.*?)</div>',
        html, re.S | re.I
    )

    date = re.search(
        r'Release date:\s*</th>\s*<td[^>]*>(.*?)</td>',
        html, re.S | re.I
    )

    author = clean_html(credit.group(1)) if credit else ""
    published = clean_html(date.group(1)) if date else ""

    try:
        published = datetime.strptime(
            published.split(",")[0].strip(),
            "%d %B %Y"
        ).strftime("%Y-%m-%d")
    except ValueError:
        published = ""

    return author, published

def main():
    wallpapers = []
    seen = set()

    for category in CATEGORIES:
        try:
            gallery = parse(f"{BASE}/images/archive/category/{category}/")
        except Exception as error:
            print(category, error)
            continue

        for link in gallery.links:
            if not re.fullmatch(r"/images/[\w-]+/?", link):
                continue

            url = urljoin(BASE, link)
            if url in seen:
                continue
            seen.add(url)

            try:
                html = fetch(url)
                page = PageParser()
                page.feed(html)
                author, published = extract_metadata(html)
                image = page.meta.get("og:image:secure_url") or page.meta.get("og:image", "")
                large = next((link for link in page.links if "/archives/images/large/" in link), None)
                if large:
                    image = large
                title = page.meta.get("og:title", "")

                if not image or not title:
                    continue

                wallpapers.append({
                    "location": url,
                    "title": title,
                    "author": author,
                    "published": published,
                    "tags": ["James Webb", category],
                    "url_img": urljoin(BASE, image).replace("http://", "https://", 1)
                })

                print("Added:", title)

            except Exception as error:
                print(url, error)

    if not wallpapers:
        raise RuntimeError("No images found")

    with open("wallpapers.json", "w", encoding="utf-8") as file:
        json.dump(wallpapers, file, ensure_ascii=False, indent=2)

    print(f"Generated {len(wallpapers)} wallpapers")

if __name__ == "__main__":
    main()
