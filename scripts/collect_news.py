#!/usr/bin/env python3
"""Collect public RSS/Atom feeds and write a static JSON edition."""
import json, re, hashlib
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from urllib.request import Request, urlopen
from xml.etree import ElementTree as ET
from pathlib import Path
FEEDS=[("ایران اینترنشنال","https://www.iranintl.com/feed"),("ایرنا","https://www.irna.ir/rss"),("ایسنا","https://www.isna.ir/rss")]
KEYWORDS={"سیاست":["دولت","مجلس","رئیس‌جمهور","رئیس جمهور","انتخابات","سیاسی","وزیر","وزارت","حکومت","رهبر","پارلمان","قوه قضاییه","سپاه","تحریم","اعتراض","زندانی سیاسی"],"اقتصاد":["اقتصاد","تورم","دلار","ارز","بورس","نفت","بنزین","قیمت","بازار","بانک","معیشت","بودجه","صادرات","واردات","طلا","سکه"],"جهان/امنیت":["اسرائیل","آمریکا","روسیه","چین","اروپا","عراق","افغانستان","پاکستان","جنگ","حمله","موشک","هسته‌ای","هسته ای","امنیتی","نظامی","خاورمیانه","غزه","لبنان","سوریه"]}
def local(tag): return tag.rsplit("}",1)[-1]
def classify(title,summary):
 t=(title+" "+summary).lower()
 for cat,words in KEYWORDS.items():
  if any(w.lower() in t for w in words): return cat
 return "جامعه/سایر"
def get_items(root,source):
 out=[]
 for node in root.iter():
  if local(node.tag) not in ("item","entry"): continue
  title=""; link=""; summary=""; date=""
  for el in node:
   tag=local(el.tag); val=(el.text or "").strip()
   if tag=="title" and not title: title=val
   elif tag=="link" and not link: link=el.attrib.get("href","") or val
   elif tag in ("description","summary","content","encoded") and not summary and val: summary=re.sub(r"\s+"," ",re.sub(r"<[^>]+>"," ",val)).strip()
   elif tag in ("pubDate","published","updated","date") and not date and val:
    try: date=parsedate_to_datetime(val).astimezone(timezone.utc).isoformat()
    except Exception: date=val
  if title and link.startswith("http"): out.append({"title":title,"url":link,"summary":summary[:360],"date":date,"source":source,"category":classify(title,summary)})
 return out
all_items=[]; statuses=[]
for source,url in FEEDS:
 try:
  req=Request(url,headers={"User-Agent":"RadarKhabar/1.0","Accept":"application/rss+xml, application/atom+xml, application/xml, text/xml"})
  with urlopen(req,timeout=25) as response: raw=response.read(5000000)
  found=get_items(ET.fromstring(raw),source); all_items.extend(found); statuses.append({"source":source,"ok":True,"items":len(found)})
 except Exception as e: statuses.append({"source":source,"ok":False,"error":str(e)[:180]})
seen=set(); unique=[]
for item in all_items:
 key=hashlib.sha256(item["url"].encode("utf-8")).hexdigest()
 if key not in seen: seen.add(key); item["id"]=key[:16]; unique.append(item)
unique.sort(key=lambda x:x.get("date",""),reverse=True)
Path("data").mkdir(exist_ok=True)
Path("data/news.json").write_text(json.dumps({"updated":datetime.now(timezone.utc).isoformat(),"items":unique[:120],"feeds":statuses},ensure_ascii=False,indent=2),encoding="utf-8")
print("Collected",len(unique),"unique stories; feed statuses:",statuses)
if not unique: raise SystemExit("No RSS stories collected; refusing to publish an empty edition.")
