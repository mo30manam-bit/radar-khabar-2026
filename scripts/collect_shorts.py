#!/usr/bin/env python3
"""Refresh the public, embeddable short-video catalogue from YouTube channel RSS."""
import json, re, time
from pathlib import Path
from urllib.request import Request, urlopen
from xml.etree import ElementTree as ET
from datetime import datetime, timezone

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/"data"/"shorts.json"
FEEDS=[
 ("BBC News · جهان","https://www.youtube.com/feeds/videos.xml?channel_id=UC16niRr50-MSBwiO3YDb3RA"),
 ("Iran International · ایران و جهان","https://www.youtube.com/feeds/videos.xml?channel_id=UCat6bC0Wrqq9Bcq7EkH_yQw"),
 ("TED-Ed · آموزش و دانش","https://www.youtube.com/feeds/videos.xml?channel_id=UCsooa4yRKGN_zEE8iknghZA"),
 ("Kurzgesagt · علم و فضا","https://www.youtube.com/feeds/videos.xml?channel_id=UCsXVk37bltHxD1rDPwtNM8Q"),
 ("National Geographic · طبیعت","https://www.youtube.com/feeds/videos.xml?channel_id=UCpVm7bg6pXKo1Pr6k5kxG9A"),
 ("IGN · بازی و سرگرمی","https://www.youtube.com/feeds/videos.xml?channel_id=UCjBp_7RuDBUYbd1LegWEJ8g"),
 ("Olympics · ورزش","https://www.youtube.com/feeds/videos.xml?channel_id=UCEgdi0XIXXZ-qJOFPf4JSKw"),
 ("The Dodo · حیوانات","https://www.youtube.com/feeds/videos.xml?channel_id=UCT0hbLDa-unWsnZ6Rjzkfug"),
 ("Vox · فرهنگ و جامعه","https://www.youtube.com/feeds/videos.xml?channel_id=UCLXo7UDZvByw2ixzpQCufnA"),
 ("Mark Rober · فناوری و سرگرمی","https://www.youtube.com/feeds/videos.xml?channel_id=UCY1kMZp36IQSyNx_9h4mpCg"),
 ("Tasty · آشپزی","https://www.youtube.com/feeds/videos.xml?channel_id=UCJFp8uSYCjXOMnkUyb3CQ3Q"),
 ("NASA · علم و فضا","https://www.youtube.com/feeds/videos.xml?channel_id=UC_aP7p621ATY_yAa8jzatoQ"),
 ("MrBeast · سرگرمی","https://www.youtube.com/feeds/videos.xml?channel_id=UCX6OQ3DkcsbYNE6H8uQQuVA"),
 ("Veritasium · علم و فناوری","https://www.youtube.com/feeds/videos.xml?channel_id=UC9-y-6csu5WGm29I7JiwpnA"),
 ("SmarterEveryDay · علم و مهندسی","https://www.youtube.com/feeds/videos.xml?channel_id=UC6107grRI4m0o2-emgoDnAA"),
 ("Dude Perfect · ورزش و سرگرمی","https://www.youtube.com/feeds/videos.xml?channel_id=UCRijo3ddMTht_IHyNSNXpNQ"),
 ("How Ridiculous · سرگرمی و آزمایش","https://www.youtube.com/feeds/videos.xml?channel_id=UCPD_bxCRGpmmeQcbe2kpPaA"),
 ("The Slow Mo Guys · علم و سرگرمی","https://www.youtube.com/feeds/videos.xml?channel_id=UCUK0HBIBWgM2c4vsPhkYY4w"),
 ("CrashCourse · آموزش","https://www.youtube.com/feeds/videos.xml?channel_id=UCX6b17PVsYBQ0ip5gyMsgpQ"),
 ("NBA · بسکتبال","https://www.youtube.com/feeds/videos.xml?channel_id=UCWJ2lWNubArHWmf3FIHbfcQ"),
]
NS={"yt":"http://www.youtube.com/xml/schemas/2015","atom":"http://www.w3.org/2005/Atom"}
def get(url,timeout=12):
 req=Request(url,headers={"User-Agent":"Mozilla/5.0 (compatible; RadarKhabar/1.0)","Accept-Language":"en-US,en;q=0.8"})
 with urlopen(req,timeout=timeout) as response:return response.read(2_000_000).decode("utf-8","replace")
def duration(video_id):
 try:
  html=get("https://www.youtube.com/watch?v="+video_id,10)
  m=re.search(r'"lengthSeconds"\s*:\s*"?(\d+)"?',html)
  return int(m.group(1)) if m else None
 except Exception:return None
def main():
 try:
  old_data=json.loads(OUT.read_text("utf-8"))
  old=old_data.get("items",[]) if isinstance(old_data,dict) else old_data
 except Exception:old=[]
 items={x.get("url"):x for x in old if isinstance(x,dict) and x.get("url")}
 for source,feed in FEEDS:
  try:
   root=ET.fromstring(get(feed))
   entries=root.findall("atom:entry",NS)
   for entry in entries[:15]:
    vid=entry.findtext("yt:videoId",default="",namespaces=NS)
    title=entry.findtext("atom:title",default="ویدیوی کوتاه",namespaces=NS).strip()
    if not vid:continue
    url="https://www.youtube.com/shorts/"+vid
    if url in items:continue
    seconds=duration(vid)
    if seconds is None or seconds>180:continue
    category=next((label for key,label in [("TED","آموزش"),("Kurzgesagt","علم و فضا"),("National Geographic","طبیعت"),("IGN","بازی"),("Olympics","ورزش"),("Dodo","حیوانات"),("Vox","فرهنگ"),("Mark Rober","فناوری"),("Tasty","آشپزی"),("NASA","علم و فضا"),("MrBeast","سرگرمی"),("Veritasium","علم و فناوری"),("SmarterEveryDay","علم و مهندسی"),("Dude Perfect","ورزش و سرگرمی"),("How Ridiculous","سرگرمی"),("Slow Mo Guys","علم و سرگرمی"),("CrashCourse","آموزش"),("NBA","ورزش"),("BBC","جهان"),("Iran","ایران و جهان")] if key.lower() in source.lower()),"عمومی")
    items[url]={"id":"yt-"+vid,"url":url,"provider":"youtube","videoId":vid,"title":title[:180],"category":category,"source":source,"duration":seconds,"createdAt":datetime.now(timezone.utc).isoformat()}
    time.sleep(.15)
  except Exception as exc:print(f"Feed skipped ({source}): {exc}")
 result=sorted(items.values(),key=lambda x:x.get("createdAt",""),reverse=True)[:500]
 if not result:raise SystemExit("No usable short videos found; keeping previous data.")
 OUT.parent.mkdir(parents=True,exist_ok=True)
 OUT.write_text(json.dumps({"updatedAt":datetime.now(timezone.utc).isoformat(),"items":result},ensure_ascii=False,indent=2)+"\n","utf-8")
 print(f"Published catalogue: {len(result)} videos")
if __name__=="__main__":main()
