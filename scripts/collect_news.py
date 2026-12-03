#!/usr/bin/env python3
"""Collect Iran-related news from public RSS/Atom feeds into the static edition."""
import json, re, hashlib, html, time
from concurrent.futures import ThreadPoolExecutor
from urllib.parse import urlencode
from html.parser import HTMLParser
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from urllib.request import Request, urlopen
from xml.etree import ElementTree as ET
from pathlib import Path

# Domestic Iranian outlets are collected in full; international feeds are filtered
# for Iran-related coverage to avoid filling the edition with unrelated world news.
FEEDS = [
    ("امین فردین | پشت پرده", "https://t.me/s/poshtehpardehtv", False, "telegram"),
    ("یاشار | WAR ROOM", "https://t.me/s/warroom", False, "telegram"),
    ("ایران اینترنشنال", "https://www.iranintl.com/feed", False),
    ("ایرنا", "https://www.irna.ir/rss", False),
    ("ایسنا", "https://www.isna.ir/rss", False),
    ("مهر", "https://www.mehrnews.com/rss", False),
    ("تسنیم", "https://www.tasnimnews.com/fa/rss/feed/0/8/0/%D9%85%D9%87%D9%85%D8%AA%D8%B1%DB%8C%D9%86-%D8%A7%D8%AE%D8%A8%D8%A7%D8%B1-%D8%A7%DB%8C%D8%B1%D8%A7%D9%86-%D9%88-%D8%AC%D9%87%D8%A7%D9%86", False),
    ("باشگاه خبرنگاران جوان", "https://www.yjc.ir/fa/rss/allnews", False),
    ("تابناک", "https://www.tabnak.ir/fa/rss/allnews", False),
    ("خبرآنلاین", "https://www.khabaronline.ir/rss", False),
    ("عصر ایران", "https://www.asriran.com/fa/rss/allnews", False),
    ("BBC فارسی", "https://feeds.bbci.co.uk/persian/rss.xml", False),
    ("رادیو فردا", "https://www.radiofarda.com/api/zrqiteuuir", False),
    ("صدای آمریکا فارسی", "https://ir.voanews.com/api/zrqiteuuir", False),
    ("دویچه‌وله فارسی", "https://rss.dw.com/rdf/rss-fa-all", False),
    ("Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", True),
    ("The Guardian", "https://www.theguardian.com/world/iran/rss", True),
    ("BBC News", "https://feeds.bbci.co.uk/news/world/rss.xml", True),
    ("Reuters", "https://www.reutersagency.com/feed/?best-topics=world-news&post_type=best", True),
    ("France 24", "https://www.france24.com/en/rss", True),
    ("DW English", "https://rss.dw.com/rdf/rss-en-all", True),
    ("NPR", "https://feeds.npr.org/1004/rss.xml", True),

    # Cinema and film
    ("Variety | سینما", "https://variety.com/feed/", False, "rss", "سینما و فیلم"),
    ("Deadline | سینما", "https://deadline.com/feed/", False, "rss", "سینما و فیلم"),
    ("The Hollywood Reporter | سینما", "https://www.hollywoodreporter.com/feed/", False, "rss", "سینما و فیلم"),

    # Anime
    ("Anime News Network", "https://www.animenewsnetwork.com/news/rss.xml?ann-edition=us", False, "rss", "انیمه"),
    ("Crunchyroll News", "https://cr-news-api-service.prd.crunchyrollsvc.com/v1/en-US/rss", False, "rss", "انیمه"),

    # Animation
    ("Animation Magazine", "https://www.animationmagazine.net/feed/", False, "rss", "انیمیشن"),
    ("Cartoon Brew", "https://www.cartoonbrew.com/feed", False, "rss", "انیمیشن"),
    ("Animation World Network", "https://www.awn.com/rss.xml", False, "rss", "انیمیشن"),

    # Sports
    ("BBC Sport", "https://feeds.bbci.co.uk/sport/rss.xml", False, "rss", "ورزش"),
    ("The Guardian | Sport", "https://www.theguardian.com/uk/sport/rss", False, "rss", "ورزش"),
    ("Sky Sports", "https://www.skysports.com/rss/11095", False, "rss", "ورزش"),
    ("Formula 1", "https://www.formula1.com/en/latest/all.xml", False, "rss", "ورزش"),

    # Artificial intelligence
    ("OpenAI News", "https://openai.com/news/rss.xml", False, "rss", "هوش مصنوعی"),
    ("Google AI Blog", "https://blog.google/technology/ai/rss/", False, "rss", "هوش مصنوعی"),
    ("The Verge | AI", "https://www.theverge.com/rss/ai-artificial-intelligence/index.xml", False, "rss", "هوش مصنوعی"),
    ("TechCrunch | AI", "https://techcrunch.com/category/artificial-intelligence/feed/", False, "rss", "هوش مصنوعی"),
    ("MIT Technology Review", "https://www.technologyreview.com/feed/", False, "rss", "هوش مصنوعی"),

    # Video games
    ("IGN | Gaming", "https://www.ign.com/rss/v2/articles/feed", False, "rss", "گیم"),
    ("Eurogamer", "https://www.eurogamer.net/feed", False, "rss", "گیم"),
    ("PC Gamer", "https://www.pcgamer.com/feeds.xml", False, "rss", "گیم"),
    ("GameSpot", "https://www.gamespot.com/feeds/news/", False, "rss", "گیم"),
]
IRAN_TERMS = [
    "iran", "iranian", "tehran", "persia", "persian", "irgc", "iran's",
    "ایران", "ایرانی", "تهران", "جمهوری اسلامی", "سپاه پاسداران", "فارس",
    "اصفهان", "شیراز", "تبریز", "مشهد", "اهواز", "کرمانشاه", "بلوچستان",
    "کردستان", "خوزستان", "قشم", "بندرعباس", "هرمزگان", "دریای عمان",
    "تنگه هرمز", "برجام", "غنی‌سازی", "غنی سازی", "نطنز", "فردو",
    "خامنه‌ای", "خامنه ای", "پزشکیان", "وزارت خارجه ایران"
]
KEYWORDS = {
    "سیاست": ["دولت","مجلس","رئیس‌جمهور","رئیس جمهور","انتخابات","سیاسی","وزیر","وزارت","حکومت","رهبر","پارلمان","قوه قضاییه","سپاه","تحریم","اعتراض","زندانی سیاسی","parliament","government","election","president","sanctions","politics"],
    "اقتصاد": ["اقتصاد","تورم","دلار","ارز","بورس","نفت","بنزین","قیمت","بازار","بانک","معیشت","بودجه","صادرات","واردات","طلا","سکه","economy","inflation","currency","oil","market","trade"],
    "جهان/امنیت": ["اسرائیل","آمریکا","روسیه","چین","اروپا","عراق","افغانستان","پاکستان","جنگ","حمله","موشک","هسته‌ای","هسته ای","امنیتی","نظامی","خاورمیانه","غزه","لبنان","سوریه","israel","united states","military","missile","nuclear","war","middle east","gulf"]
}
def local(tag):
    return tag.rsplit("}", 1)[-1].lower()
def clean(value):
    value = html.unescape(value or "")
    value = re.sub(r"<[^>]+>", " ", value)
    return re.sub(r"\s+", " ", value).strip()
def classify(title, summary):
    text = (title + " " + summary).lower()
    for category, words in KEYWORDS.items():
        if any(word.lower() in text for word in words):
            return category
    return "جامعه/سایر"
class TelegramParser(HTMLParser):
    """Extract public posts from Telegram's channel preview page."""
    def __init__(self):
        super().__init__()
        self.stack = []
        self.current = None
        self.capture_text = False
        self.text_depth = 0
        self.message_depth = 0
        self.items = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        classes = attrs.get("class", "").split()
        depth = len(self.stack) + 1
        if tag == "div" and "tgme_widget_message" in classes and "tgme_widget_message_wrap" not in classes:
            self.current = {"title": "", "url": "", "summary": "", "date": "", "source": ""}
            self.message_depth = depth
            post = attrs.get("data-post", "")
            if post:
                self.current["url"] = "https://t.me/" + post
        if self.current and tag == "div" and "tgme_widget_message_text" in classes:
            self.capture_text = True
            self.text_depth = depth
        if self.current and tag == "a" and "tgme_widget_message_date" in classes:
            self.current["url"] = attrs.get("href", self.current["url"])
        if self.current and tag == "time" and attrs.get("datetime"):
            self.current["date"] = attrs["datetime"]
        if tag not in ("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr"):
            self.stack.append(tag)

    def handle_data(self, data):
        if self.current and self.capture_text and data.strip():
            self.current["summary"] += data.strip() + " "

    def handle_endtag(self, tag):
        if self.capture_text and tag == "div" and len(self.stack) == self.text_depth:
            self.capture_text = False
        if self.current and tag == "div" and len(self.stack) == self.message_depth:
            summary = clean(self.current.get("summary", ""))
            link = self.current.get("url", "")
            if summary and link.startswith("http"):
                self.current["title"] = summary[:180]
                self.current["summary"] = summary[:420]
                self.items.append(self.current)
            self.current = None
        if self.stack:
            self.stack.pop()


def get_telegram_items(raw, source):
    parser = TelegramParser()
    parser.feed(raw.decode("utf-8", errors="replace"))
    results = []
    for item in parser.items:
        item["source"] = source
        item["category"] = classify(item["title"], item["summary"])
        results.append(item)
    return results[-50:]


def get_items(root, source, filter_iran):
    found = []
    for node in root.iter():
        if local(node.tag) not in ("item", "entry"):
            continue
        title = link = summary = date = image_url = ""
        for el in node:
            tag = local(el.tag)
            val = clean(el.text)
            candidate = el.attrib.get("url", "") or el.attrib.get("href", "")
            mime = (el.attrib.get("type", "") or "").lower()
            if tag in ("content", "thumbnail", "enclosure", "image") and candidate.startswith(("http://", "https://")) and (not mime or "image" in mime or tag != "enclosure") and not image_url:
                image_url = candidate
            if tag in ("description", "summary", "encoded", "content") and not image_url:
                match = re.search(r'<img[^>]+(?:src|data-src)=["\']([^"\']+)', el.text or "", re.I)
                if match and match.group(1).startswith(("http://", "https://")):
                    image_url = html.unescape(match.group(1))
            if tag == "title" and not title:
                title = val
            elif tag == "link" and not link:
                link = el.attrib.get("href", "") or val
            elif tag in ("description", "summary", "content", "encoded") and not summary and val:
                summary = val
            elif tag in ("pubdate", "published", "updated", "date") and not date and val:
                try:
                    date = parsedate_to_datetime(val).astimezone(timezone.utc).isoformat()
                except Exception:
                    date = val
        if not title or not link.startswith("http"):
            continue
        if filter_iran and not any(term.lower() in (title + " " + summary).lower() for term in IRAN_TERMS):
            continue
        found.append({
            "title": title, "url": link, "summary": summary[:420], "date": date,
            "source": source, "category": classify(title, summary), "image_url": image_url
        })
    return found

all_items, statuses = [], []

def fetch_feed(feed):
    source, url, filter_iran = feed[:3]
    parser_type = feed[3] if len(feed) > 3 else "rss"
    category_override = feed[4] if len(feed) > 4 else None
    try:
        req = Request(url, headers={
            "User-Agent": "RadarKhabar/1.2 (+https://github.com/mo30manam-bit/radar-khabar-2026)",
            "Accept": "application/rss+xml, application/atom+xml, application/xml, text/xml"
        })
        with urlopen(req, timeout=15) as response:
            raw = response.read(5000000)
        items = get_telegram_items(raw, source) if parser_type == "telegram" else get_items(ET.fromstring(raw), source, filter_iran)
        if category_override:
            for item in items:
                item["category"] = category_override
        return items, {"source": source, "ok": True, "items": len(items)}
    except Exception as exc:
        return [], {"source": source, "ok": False, "items": 0, "error": str(exc)[:180]}

# Fetch publishers concurrently instead of waiting up to 25 seconds for each feed in sequence.
with ThreadPoolExecutor(max_workers=12) as pool:
    results = list(pool.map(fetch_feed, FEEDS))
for items, status in results:
    all_items.extend(items)
    statuses.append(status)
print("Feed collection:", sum(1 for status in statuses if status["ok"]), "of", len(FEEDS), "sources succeeded")

# Translate non-Persian headlines and summaries before publishing.
# Original text is retained in the JSON for transparency and source verification.
def needs_persian_translation(value):
    value = value or ""
    latin = len(re.findall(r"[A-Za-z]", value))
    persian = sum(1 for char in value if chr(0x0600) <= char <= chr(0x06FF))
    return latin >= 8 and persian < max(4, (latin + persian) * 0.25)

def translate_to_persian(value):
    if not value or not needs_persian_translation(value):
        return value
    query = urlencode({
        "client": "gtx", "sl": "auto", "tl": "fa",
        "dt": "t", "q": value
    })
    request = Request(
        "https://translate.googleapis.com/translate_a/single?" + query,
        headers={"User-Agent": "Mozilla/5.0 (compatible; RadarKhabar/1.2)"}
    )
    last_error = None
    for attempt in range(3):
        try:
            with urlopen(request, timeout=10) as response:
                translated = json.loads(response.read().decode("utf-8"))
            parts = translated[0] if translated and translated[0] else []
            result = "".join(part[0] for part in parts if part and part[0]).strip()
            if not result:
                raise ValueError("Translation service returned an empty result")
            return result
        except Exception as exc:
            last_error = exc
            if attempt < 2:
                time.sleep(2 ** (attempt + 1))
    raise last_error

def translate_item(item):
    title = item.get("title", "")
    summary = item.get("summary", "")
    try:
        translated_title = translate_to_persian(title)
        translated_summary = translate_to_persian(summary)
        changed = translated_title != title or translated_summary != summary
        if changed:
            item["original_title"] = title
            if summary:
                item["original_summary"] = summary
            item["title"] = translated_title
            item["summary"] = translated_summary
        item["language"] = "fa"
        item["translated"] = changed
        return item, False
    except Exception as exc:
        # Never discard a valid story because the translation provider is rate-limiting.
        # Keep the original headline and source link; the site can still show the story.
        print("Translation unavailable; retaining original story:", item.get("url", ""), str(exc)[:120])
        item["language"] = "en" if needs_persian_translation(title) else "fa"
        item["translated"] = False
        return item, True

translation_failures = 0
translated_items = []
with ThreadPoolExecutor(max_workers=8) as pool:
    for news_item, failed in pool.map(translate_item, all_items):
        if failed:
            translation_failures += 1
        # Prefer the Persian translation whenever it succeeds. If translation
        # is unavailable, publish the original-language story instead of dropping it.
        if news_item:
            translated_items.append(news_item)
all_items = translated_items
print("News edition:", len(all_items), "stories retained; translation failures:", translation_failures)

seen, unique = set(), []
for item in all_items:
    key = hashlib.sha256(item["url"].split("#")[0].encode("utf-8")).hexdigest()
    if key not in seen:
        seen.add(key)
        item["id"] = key[:16]
        unique.append(item)
priority = [
    "امین فردین | پشت پرده",
    "یاشار | WAR ROOM",
    "ایران اینترنشنال",
]
ordered = []
for source_name in priority:
    group = [item for item in unique if item.get("source") == source_name]
    group.sort(key=lambda item: item.get("date", ""), reverse=True)
    ordered.extend(group)
others = [item for item in unique if item.get("source") not in priority]
others.sort(key=lambda item: item.get("date", ""), reverse=True)
unique = ordered + others

# Enrich image-less stories with the publisher's own Open Graph image.
# This uses article metadata only; it does not copy article text or fabricate documentary photos.
def publisher_image(item):
    if item.get("image_url") or not item.get("url", "").startswith(("http://", "https://")):
        return item
    try:
        req = Request(item["url"], headers={"User-Agent": "Mozilla/5.0 (compatible; RadarKhabar/1.2)", "Accept": "text/html"})
        with urlopen(req, timeout=7) as response:
            raw = response.read(350000).decode("utf-8", errors="replace")
        patterns = [
            r"<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)",
            r"<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']",
            r"<meta[^>]+name=[\"']twitter:image[\"'][^>]+content=[\"']([^\"']+)",
        ]
        for pattern in patterns:
            match = re.search(pattern, raw, re.I)
            if match:
                image = html.unescape(match.group(1)).strip()
                if image.startswith("//"):
                    image = "https:" + image
                if image.startswith(("http://", "https://")):
                    item["image_url"] = image
                    break
    except Exception:
        pass
    return item

# Spread enrichment across categories so every news section can receive photos.
image_candidates = []
for category in ("سیاست", "اقتصاد", "جهان/امنیت", "جامعه/سایر", "سینما و فیلم", "انیمه", "انیمیشن", "ورزش", "گیم"):
    image_candidates.extend([item for item in unique if item.get("category") == category and not item.get("image_url")][:25])
# Keep the original story order and avoid processing the same item twice.
candidate_ids = {item.get("id") for item in image_candidates}
image_candidates = [item for item in unique if item.get("id") in candidate_ids]
with ThreadPoolExecutor(max_workers=10) as pool:
    enriched = list(pool.map(publisher_image, image_candidates))
enriched_by_id = {item.get("id"): item for item in enriched}
unique = [enriched_by_id.get(item.get("id"), item) for item in unique]

Path("data").mkdir(exist_ok=True)
payload = {
    "updated": datetime.now(timezone.utc).isoformat(),
    "items": unique[:500],
    "feeds": statuses,
    "source_count": len(FEEDS),
    "successful_sources": sum(1 for status in statuses if status["ok"]),
    "translation_failures": translation_failures,
    "language": "fa"
}
Path("data/news.json").write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
print("Collected", len(unique), "unique stories across Iran, entertainment, sports and gaming from", payload["successful_sources"], "of", len(FEEDS), "feeds")
if not unique:
    raise SystemExit("No RSS stories collected; refusing to publish an empty edition.")
