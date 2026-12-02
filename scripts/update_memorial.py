#!/usr/bin/env python3
"""Daily, source-attributed update for the 18–19 Dey 1404 memorial list.

Only archive records graded A/B/C are added to the public memorial.
Grade D records are kept in a separate review queue and are never presented
as confirmed deaths. The source archive remains linked on every profile.
"""
import json
import re
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urlencode, urljoin, urlparse, parse_qs
from urllib.request import Request, urlopen

BASE = "https://theiranmassacre.com"
NAMES_PATH = "/fa/names"
FROM = "2026-01-08"
TO = "2026-01-09"
OUT = Path("data/memorial.json")
REVIEW_OUT = Path("data/memorial-review.json")
HEADERS = {"User-Agent": "RadarKhabar/1.0 (public memorial index; source attribution; contact via repository)"}

def latin_digits(s):
    return s.translate(str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩", "01234567890123456789"))

class PageParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links = []
        self.anchor = None
    def handle_starttag(self, tag, attrs):
        if tag == "a":
            attrs = dict(attrs)
            self.anchor = {"href": attrs.get("href", ""), "text": ""}
    def handle_data(self, data):
        if self.anchor is not None:
            self.anchor["text"] += data
    def handle_endtag(self, tag):
        if tag == "a" and self.anchor is not None:
            self.links.append(self.anchor)
            self.anchor = None

def page_url(page):
    query = {
        "from": FROM, "to": TO, "page": str(page),
        "tier[0]": "A", "tier[1]": "B", "tier[2]": "C", "tier[3]": "D"
    }
    return BASE + NAMES_PATH + "?" + urlencode(query)

def fetch_page(page):
    req = Request(page_url(page), headers=HEADERS)
    with urlopen(req, timeout=35) as response:
        raw = response.read(8_000_000)
    parser = PageParser()
    parser.feed(raw.decode("utf-8", errors="replace"))
    return parser.links

def parse_person(link):
    href = link.get("href", "")
    text = re.sub(r"\s+", " ", link.get("text", "")).strip()
    if "/fa/p/" not in href or "جاویدنام" not in text:
        return None
    level_match = re.match(r"\s*([ABCD])\s+", text)
    if not level_match:
        return None
    level = level_match.group(1)
    if not re.search(r"(۱۸|۱۹)\s*دی", text):
        return None
    parts = [p.strip() for p in re.split(r"\s*[·•]\s*", text) if p.strip()]
    if len(parts) < 2:
        return None
    first = re.sub(r"^\s*[ABCD]\s+", "", parts[0])
    first = re.sub(r"^جاویدنام\s*", "", first).strip()
    age_match = re.search(r"\s+(\d{1,3})\s*ساله\s*$", first)
    age = age_match.group(1) if age_match else ""
    name = first[:age_match.start()].strip() if age_match else first.strip()
    day_part = next((p for p in reversed(parts) if re.search(r"(۱۸|۱۹)\s*دی", p)), "")
    day_match = re.search(r"(۱۸|۱۹)\s*دی", day_part)
    if not name or not day_match:
        return None
    day = "۱۸ دی ۱۴۰۴" if day_match.group(1) == "۱۸" else "۱۹ دی ۱۴۰۴"
    city_parts = parts[1:]
    city_parts = [p for p in city_parts if not re.search(r"(۱۸|۱۹)\s*دی", p)]
    city = "، ".join(city_parts).strip()
    profile_url = urljoin(BASE, href)
    profile_id = urlparse(profile_url).path.rsplit("/", 1)[-1]
    return {
        "id": profile_id, "name": name, "age": age, "city": city,
        "day": day, "evidence_level": level, "source_url": profile_url,
        "source_name": "بایگانی کشتار ایران"
    }

def profile_image(profile_url):
    """Return a portrait URL only from an explicitly linked individual profile page."""
    if not profile_url or not profile_url.startswith("https://javidaniran.org/children/"):
        return ""
    try:
        req = Request(profile_url, headers={**HEADERS, "Accept": "text/html"})
        with urlopen(req, timeout=15) as response:
            raw = response.read(2_000_000).decode("utf-8", errors="replace")
        patterns = [
            r'<meta[^>]+property=["\']og:image["\'][^>]+content=["\']([^"\']+)',
            r'<meta[^>]+content=["\']([^"\']+)["\'][^>]+property=["\']og:image["\']',
            r'(["\'])(https://javidaniran\.org/media/memorial/profiles/[^"\']+\.(?:jpg|jpeg|png|webp)(?:\?[^"\']*)?)\1'
        ]
        for pattern in patterns:
            match = re.search(pattern, raw, re.I)
            if match:
                candidate = match.group(2) if len(match.groups()) > 1 and match.group(2) else match.group(1)
                if candidate.startswith("https://javidaniran.org/media/memorial/profiles/"):
                    return candidate
    except Exception as exc:
        print("Portrait lookup unavailable:", profile_url, str(exc)[:100])
    return ""

def main():
    OUT.parent.mkdir(exist_ok=True)
    if not OUT.exists():
        raise SystemExit("data/memorial.json is missing; refusing to create an empty memorial.")
    memorial = json.loads(OUT.read_text(encoding="utf-8"))
    # Fill portraits only where an individual profile URL was already vetted
    # and explicitly recorded; never guess a person's image from their name.
    portraits_added = 0
    for day in memorial.get("days", []):
        for person in day.get("people", []):
            if person.get("image_url") or not person.get("javidan_url"):
                continue
            portrait = profile_image(person["javidan_url"])
            if portrait:
                person["image_url"] = portrait
                person["image_credit"] = "جاویدان ایران"
                person["image_source_url"] = person["javidan_url"]
                portraits_added += 1
    print(f"Added {portraits_added} sourced portraits from linked profiles.")
    first_links = fetch_page(1)
    max_page = 1
    for link in first_links:
        href = link.get("href", "")
        if "/fa/names" in href:
            values = parse_qs(urlparse(href).query).get("page", [])
            for value in values:
                try: max_page = max(max_page, int(latin_digits(value)))
                except ValueError: pass
    # The archive's pagination exposes the last page number on page one.
    if max_page == 1:
        for link in first_links:
            m = re.search(r"page=(\d+)", link.get("href", ""))
            if m: max_page = max(max_page, int(m.group(1)))
    if max_page > 400:
        raise SystemExit(f"Unexpected archive page count: {max_page}")

    pages = {1: first_links}
    errors = []
    with ThreadPoolExecutor(max_workers=6) as pool:
        futures = {pool.submit(fetch_page, p): p for p in range(2, max_page + 1)}
        for future in as_completed(futures):
            page = futures[future]
            try:
                pages[page] = future.result()
            except Exception as exc:
                errors.append(f"page {page}: {exc}")
    if errors:
        raise SystemExit("Incomplete archive scan; no data was published. " + "; ".join(errors[:8]))

    public = {}
    pending = {}
    for page in range(1, max_page + 1):
        for link in pages[page]:
            person = parse_person(link)
            if not person:
                continue
            target = public if person["evidence_level"] in ("A", "B", "C") else pending
            target[person["id"]] = person

    if not public and not pending:
        raise SystemExit("No memorial records parsed; refusing to overwrite the existing data.")

    existing_ids = set()
    for day in memorial.get("days", []):
        for person in day.get("people", []):
            if person.get("id"):
                existing_ids.add(person["id"])

    by_day = {d["date"]: d for d in memorial.get("days", [])}
    for day_name in ("۱۸ دی ۱۴۰۴", "۱۹ دی ۱۴۰۴"):
        if day_name not in by_day:
            by_day[day_name] = {"date": day_name, "source": page_url(1), "people": []}
            memorial.setdefault("days", []).append(by_day[day_name])

    added = 0
    for person in public.values():
        day = by_day[person["day"]]
        known = {p.get("id") for p in day["people"] if p.get("id")}
        # Also avoid duplicating manually curated entries by exact name.
        if person["id"] in known or any(p.get("name") == person["name"] for p in day["people"]):
            continue
        day["people"].append({k: v for k, v in person.items() if k != "day"})
        added += 1

    checked = datetime.now(timezone.utc).isoformat()
    memorial["updated"] = checked
    memorial["last_checked"] = checked
    memorial["archive"] = {
        "name": "بایگانی کشتار ایران",
        "url": BASE + "/fa/stats",
        "filtered_url": page_url(1),
        "pages_scanned": max_page,
        "public_records_found": len(public),
        "review_records_found": len(pending),
        "new_public_records_added": added,
        "verification_policy": "A/B/C فقط با پیوند پرونده منبع نمایش داده می‌شوند؛ D در صف بررسی می‌ماند."
    }
    memorial["note"] = (
        "این فهرست کامل نیست. نام‌های افزوده‌شده از بایگانی کشتار ایران با پیوند مستقیم به پرونده منبع هستند. "
        "سطح A یعنی دست‌کم دو گزارش مستقل، B یعنی یک گزارش سازمانی/رسانه‌ای بررسی‌شده، "
        "C یعنی شهادت مستقیم یا گزارش مردمی بررسی‌شده؛ موارد D تا زمان بررسی منتشر نمی‌شوند. "
        "اطلاعات ممکن است با اصلاح منبع تغییر کند."
    )
    OUT.write_text(json.dumps(memorial, ensure_ascii=False, indent=2), encoding="utf-8")

    review_payload = {
        "updated": checked,
        "note": "این موارد سرنخ‌های سطح D هستند و تأییدشده محسوب نمی‌شوند؛ برای همین در بخش عمومی یادبود منتشر نمی‌شوند.",
        "source": BASE + "/fa/stats",
        "items": list(pending.values())
    }
    REVIEW_OUT.write_text(json.dumps(review_payload, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Scanned {max_page} pages; public records {len(public)}; review-only {len(pending)}; newly added {added}.")

if __name__ == "__main__":
    main()
