#!/usr/bin/env python3
"""Discover every row in Yarmahmoodi's Dey 1404 memorial event pages.

This output is a lead/review queue only. It never publishes an unverified name
into data/memorial.json. Independent evidence is required before public addition.
"""
import hashlib
import json
import re
import time
from datetime import datetime, timezone
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import quote, unquote, urljoin, urlparse
from urllib.request import Request, urlopen

BASE = "https://yarmahmoodi.com/namha/rokhdad/" + quote("خیزش-دی-۱۴۰۴", safe="") + "/"
OUT = Path("data/yarmahmoodi-candidates.json")
MAX_PAGES = 60
MIN_EXPECTED_ROWS = 4000
HEADERS = {
    "User-Agent": "RadarKhabar/1.0 (memorial source discovery; attribution retained)",
    "Accept": "text/html",
}

class PageParser(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.rows = []
        self.links = []
        self.row = None
        self.cell = None
        self.anchor = None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "tr":
            self.row = []
        elif tag in ("td", "th") and self.row is not None:
            self.cell = {"parts": [], "links": []}
        elif tag == "a":
            href = attrs.get("href", "")
            self.links.append(href)
            if self.cell is not None:
                self.anchor = {"href": href, "parts": []}

    def handle_data(self, data):
        if self.cell is not None:
            self.cell["parts"].append(data)
            if self.anchor is not None:
                self.anchor["parts"].append(data)

    def handle_endtag(self, tag):
        if tag == "a" and self.anchor is not None:
            label = clean("".join(self.anchor["parts"]))
            self.cell["links"].append({
                "href": self.anchor["href"], "text": label
            }) if self.cell is not None else None
            self.anchor = None
        elif tag in ("td", "th") and self.cell is not None:
            self.cell["text"] = clean("".join(self.cell.pop("parts")))
            self.row.append(self.cell)
            self.cell = None
        elif tag == "tr" and self.row is not None:
            if self.row:
                self.rows.append(self.row)
            self.row = None

def clean(value):
    return re.sub(r"\s+", " ", (value or "")).strip()

def normalize_name(value):
    value = (value or "").replace("\u200c", "").replace("ـ", "")
    return re.sub(r"\s+", "", value).replace("ي", "ی").replace("ك", "ک").lower()

def page_url(page):
    return BASE if page == 1 else urljoin(BASE, f"{page}/")

def candidate_id(name, age, date, city, reported_status, under18):
    identity = "|".join((
        normalize_name(name), clean(age), clean(date), normalize_name(city),
        clean(reported_status), str(bool(under18))
    ))
    return hashlib.sha256(identity.encode("utf-8")).hexdigest()[:20]

def existing_match_status(row, existing_records):
    matches = [p for p in existing_records if normalize_name(p.get("name", "")) == normalize_name(row["name"])]
    if not matches:
        return "needs_independent_crosscheck"
    for p in matches:
        same_city = bool(row["city_as_listed"]) and normalize_name(row["city_as_listed"]) == normalize_name(p.get("city", ""))
        same_day = bool(row["date_as_listed"]) and normalize_name(row["date_as_listed"]) == normalize_name(p.get("day", ""))
        if same_city and same_day:
            return "already_in_memorial_exact"
    return "possible_name_match"

def fetch_page(page):
    url = page_url(page)
    request = Request(url, headers=HEADERS)
    with urlopen(request, timeout=40) as response:
        if response.status != 200:
            raise RuntimeError(f"page {page}: HTTP {response.status}")
        raw = response.read(8_000_000)
    parser = PageParser()
    parser.feed(raw.decode("utf-8", errors="replace"))
    if not parser.rows:
        raise RuntimeError(f"page {page}: no table rows parsed")
    max_page = 0
    base_path = unquote(urlparse(BASE).path).rstrip("/") + "/"
    for href in parser.links:
        absolute = urljoin(url, href)
        path = unquote(urlparse(absolute).path)
        if path.startswith(base_path):
            suffix = path[len(base_path):].strip("/")
            if suffix.isdigit():
                max_page = max(max_page, int(suffix))
    return parser, max_page

def parse_rows(parser, page):
    output = []
    for cells in parser.rows:
        if len(cells) < 4:
            continue
        name = clean(cells[0]["text"])
        if not name or name in ("نام", "نام و نام خانوادگی"):
            continue
        under18 = "زیر ۱۸ سال" in name or "زیر 18 سال" in name
        name = clean(re.sub(r"زیر\s*۱۸\s*سال|زیر\s*18\s*سال", "", name))
        name = name.replace("*", "").strip()
        if not name:
            continue
        age = clean(cells[1]["text"]) if len(cells) > 1 else ""
        date = clean(cells[2]["text"]) if len(cells) > 2 else ""
        city = clean(cells[3]["text"]) if len(cells) > 3 else ""
        reported_status = clean(cells[4]["text"]) if len(cells) > 4 else ""
        individual = ""
        for link in cells[0].get("links", []):
            if link.get("href"):
                individual = urljoin(page_url(page), link["href"])
                break
        record_id = candidate_id(name, age, date, city, reported_status, under18)
        output.append({
            "id": record_id,
            "variant_group_key": normalize_name(name),
            "name": name,
            "age_as_listed": age,
            "under_18_label": under18,
            "date_as_listed": date,
            "city_as_listed": city,
            "reported_status": reported_status,
            "source_page": page_url(page),
            "individual_source_url": individual or None,
            "review_status": "needs_independent_crosscheck",
        })
    return output

def main():
    memorial_path = Path("data/memorial.json")
    if not memorial_path.exists():
        raise SystemExit("data/memorial.json is missing; refusing to run.")
    memorial = json.loads(memorial_path.read_text(encoding="utf-8"))
    existing_records = [
        {"name": person.get("name", ""), "day": day.get("date", ""), "city": person.get("city", "")}
        for day in memorial.get("days", [])
        for person in day.get("people", [])
        if person.get("name")
    ]

    first, discovered_max = fetch_page(1)
    if discovered_max < 2:
        raise SystemExit("Could not discover Yarmahmoodi pagination; refusing a partial scan.")
    if discovered_max > MAX_PAGES:
        raise SystemExit(f"Unexpected page count {discovered_max}; safety limit is {MAX_PAGES}.")

    pages = {1: first}
    errors = []
    for page in range(2, discovered_max + 1):
        try:
            pages[page], _ = fetch_page(page)
        except Exception as exc:
            errors.append(str(exc))
        time.sleep(0.35)
    if errors:
        raise SystemExit("Incomplete Yarmahmoodi scan; previous candidate file preserved. " + "; ".join(errors[:8]))

    candidates = {}
    per_page = {}
    for page in range(1, discovered_max + 1):
        rows = parse_rows(pages[page], page)
        if not rows:
            raise SystemExit(f"Page {page} returned no parsed memorial rows; refusing a partial scan.")
        per_page[str(page)] = len(rows)
        for row in rows:
            row["review_status"] = existing_match_status(row, existing_records)
            candidates[row["id"]] = row

    if len(candidates) < MIN_EXPECTED_ROWS:
        raise SystemExit(f"Only {len(candidates)} candidates parsed; expected at least {MIN_EXPECTED_ROWS}. Previous candidate file preserved.")
    payload = {
        "updated": datetime.now(timezone.utc).isoformat(),
        "source": "اندیشکده یارمحمودی – جاویدنامان خیزش دی ۱۴۰۴",
        "source_url": BASE,
        "pages_scanned": discovered_max,
        "rows_per_page": per_page,
        "candidate_count": len(candidates),
        "note": "این فایل فقط صف سرنخ‌یابی است. هیچ نامی صرفاً بر پایه یارمحمودی به فهرست عمومی افزوده نمی‌شود؛ برای افزودن به data/memorial.json تطبیق مستقل و منبع قابل ارجاع لازم است.",
        "items": list(candidates.values()),
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Scanned {discovered_max} Yarmahmoodi pages; parsed {len(candidates)} candidate rows.")

if __name__ == "__main__":
    main()
