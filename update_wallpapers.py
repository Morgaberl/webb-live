
import json
import re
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
                page = parse(url)
                image = page.meta.get("og:image", "")
                title = page.meta.get("og:title", "")

                if not image or not title:
                    continue

                wallpapers.append({
                    "location": url,
                    "title": title,
                    "author": "ESA/Webb - see original image credits",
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
