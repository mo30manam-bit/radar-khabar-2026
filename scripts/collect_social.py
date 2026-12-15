#!/usr/bin/env python3
"""Collect public political posts through documented public endpoints."""
import os, json, re, html, time, hashlib
from pathlib import Path
from datetime import datetime, timezone
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from urllib.error import HTTPError
from concurrent.futures import ThreadPoolExecutor

ROOT=Path(__file__).resolve().parents[1]
CONFIG=ROOT/"data"/"social_accounts.json"
OUTPUT=ROOT/"data"/"social.json"
NOW=datetime.now(timezone.utc)

def now(): return NOW.isoformat()
def read(path, fallback):
    try: return json.loads(path.read_text(encoding="utf-8"))
    except Exception: return fallback

def get_json(url, headers=None, timeout=25):
    req=Request(url,headers={"User-Agent":"RadarKhabar-SocialMonitor/1.0","Accept":"application/json",**(headers or {})})
    with urlopen(req,timeout=timeout) as res: return json.loads(res.read().decode("utf-8"))

def get_text(url, timeout=25):
    req=Request(url,headers={"User-Agent":"Mozilla/5.0 (compatible; RadarKhabar-SocialMonitor/1.0)"})
    with urlopen(req,timeout=timeout) as res: return res.read(3000000).decode("utf-8",errors="replace")

def item_id(platform, url, native):
    return hashlib.sha256((platform+"|"+(native or url)).encode()).hexdigest()[:24]

def translate_fa(source):
    source=(source or "").strip()
    if not source: return ""
    if not re.search(r"[A-Za-z\u0590-\u05ff]",source): return source
    chunks=[]; rest=source
    while rest:
        if len(rest)<=3800: chunks.append(rest); break
        cut=max(rest.rfind("\n",0,3800),rest.rfind(" ",0,3800))
        if cut<1200: cut=3800
        chunks.append(rest[:cut]); rest=rest[cut:].lstrip()
    output=[]
    for chunk in chunks:
        query=urlencode({"client":"gtx","sl":"auto","tl":"fa","dt":"t","q":chunk})
        last=None
        for attempt in range(3):
            try:
                payload=get_json("https://translate.googleapis.com/translate_a/single?"+query,timeout=20)
                output.append("".join(p[0] for p in (payload[0] or []) if p and p[0])); last=None; break
            except Exception as exc:
                last=exc; time.sleep(1.5*(attempt+1))
        if last: raise RuntimeError("translation_failed: "+str(last)[:180])
    return "\n".join(output).strip()

def make_item(person,platform,handle,text,url,published,native="",kind="post",media=None):
    text=(text or "").strip()
    if not text or not url: return None
    row={"id":item_id(platform,url,native),"person_id":person["id"],"person":person["name"],
         "person_en":person["name_en"],"platform":platform,"handle":handle,"kind":kind,
         "url":url,"published_at":published or None,"collected_at":now(),
         "original_text":text,"translation_fa":None,"translation_status":"pending","media":media or []}
    try: row["translation_fa"]=translate_fa(text); row["translation_status"]="translated"
    except Exception as exc: row["translation_status"]="failed"; row["translation_error"]=str(exc)[:180]
    return row

def collect_x(person,account,old):
    bearer=os.getenv("X_BEARER_TOKEN","").strip()
    handle=account["handle"].lstrip("@")
    if not bearer: return [],{"platform":"x","account":handle,"ok":False,"status":"needs_token","items":0}
    params={"query":"from:"+handle,"max_results":100,
      "tweet.fields":"id,text,created_at,conversation_id,referenced_tweets,attachments,entities,lang",
      "expansions":"attachments.media_keys,referenced_tweets.id,author_id",
      "media.fields":"type,url,preview_image_url,alt_text,duration_ms","sort_order":"recency"}
    since=(old.get("x_since_ids") or {}).get(handle)
    if since: params["since_id"]=since
    endpoint="https://api.x.com/2/tweets/search/recent?"
    url=endpoint+urlencode(params); found=[]; newest=None; pages=0
    while url and pages<20:
        data=get_json(url,{"Authorization":"Bearer "+bearer}); pages+=1
        includes=data.get("includes") or {}
        media_map={m.get("media_key"):m for m in includes.get("media",[]) if m.get("media_key")}
        for post in data.get("data") or []:
            pid=post.get("id","")
            if pid and (newest is None or int(pid)>int(newest)): newest=pid
            refs=post.get("referenced_tweets") or []
            kind="repost" if any(r.get("type")=="retweeted" for r in refs) else ("reply_or_quote" if refs else "post")
            media=[media_map[k] for k in (post.get("attachments") or {}).get("media_keys",[]) if k in media_map]
            row=make_item(person,"x",handle,post.get("text"),"https://x.com/"+handle+"/status/"+pid,
                          post.get("created_at"),pid,kind,media)
            if row: found.append(row)
        nxt=(data.get("meta") or {}).get("next_token")
        if nxt: params["next_token"]=nxt; url=endpoint+urlencode(params)
        else: url=None
    return found,{"platform":"x","account":handle,"ok":True,"status":"ok","items":len(found),"pages":pages,"newest_id":newest}

def collect_bluesky(person,account,known_ids):
    handle=account["handle"].lstrip("@"); cursor=None; found=[]; pages=0; stop_at_existing=False
    while pages<20:
        params={"actor":handle,"limit":100}
        if cursor: params["cursor"]=cursor
        data=get_json("https://public.api.bsky.app/xrpc/app.bsky.feed.getAuthorFeed?"+urlencode(params)); pages+=1
        feed=data.get("feed") or []
        for entry in feed:
            post=entry.get("post") or {}; record=post.get("record") or {}
            uri=post.get("uri",""); rkey=uri.rsplit("/",1)[-1]
            if item_id("bluesky","",uri) in known_ids:
                stop_at_existing=True
                break
            author=(post.get("author") or {}).get("handle",handle)
            reason=entry.get("reason") or {}
            kind="repost" if reason.get("$type","").endswith("reasonRepost") else ("reply" if record.get("reply") else "post")
            row=make_item(person,"bluesky",author,record.get("text"),
              "https://bsky.app/profile/"+author+"/post/"+rkey,record.get("createdAt"),uri,kind)
            if row: found.append(row)
        cursor=data.get("cursor")
        # On the first run, seed only the latest page. Later runs page backward
        # only until the first previously stored post is reached.
        if stop_at_existing or not known_ids or not cursor or len(feed)<100: break
    return found,{"platform":"bluesky","account":handle,"ok":True,"status":"ok","items":len(found),"pages":pages}

def collect_telegram(person,account):
    handle=account["handle"].lstrip("@"); raw=get_text("https://t.me/s/"+handle)
    # Parse each public message container without requiring a logged-in Telegram session.
    blocks=re.findall(r'<div class="tgme_widget_message_wrap[^"]*"[\s\S]*?</div>\s*</div>',raw)
    found=[]
    for block in blocks:
        post=re.search(r'data-post="([^"]+)"',block)
        body=re.search(r'<div class="tgme_widget_message_text[^"]*"[^>]*>([\s\S]*?)</div>',block)
        date=re.search(r'<time datetime="([^"]+)"',block)
        if not post or not body: continue
        txt=re.sub(r"<br\s*/?>","\n",body.group(1),flags=re.I)
        txt=html.unescape(re.sub(r"<[^>]+>"," ",txt)); txt=re.sub(r"\s+"," ",txt).strip()
        row=make_item(person,"telegram",handle,txt,"https://t.me/"+post.group(1),
                      date.group(1) if date else None,post.group(1))
        if row: found.append(row)
    return found[-80:],{"platform":"telegram","account":handle,"ok":True,"status":"ok","items":len(found[-80:])}

def collect_youtube(person,account,known_ids):
    channel=account.get("channel_id","").strip()
    if not channel: return [],{"platform":"youtube","account":account.get("handle",""),"ok":False,"status":"channel_id_needed","items":0}
    import xml.etree.ElementTree as ET
    root=ET.fromstring(get_text("https://www.youtube.com/feeds/videos.xml?channel_id="+channel))
    ns={"a":"http://www.w3.org/2005/Atom","yt":"http://www.youtube.com/xml/schemas/2015"}
    found=[]; transcript_count=0; transcript_errors=0
    for entry in root.findall("a:entry",ns):
        video=entry.findtext("yt:videoId",default="",namespaces=ns)
        title=entry.findtext("a:title",default="",namespaces=ns)
        link=entry.find("a:link",ns)
        url=link.attrib.get("href","") if link is not None else "https://www.youtube.com/watch?v="+video
        published=entry.findtext("a:published",default="",namespaces=ns)
        if item_id("youtube",url,video) in known_ids:
            continue
        description=entry.findtext("a:content",default="",namespaces=ns)
        body=description or title
        kind="video"
        transcript_status="unavailable"
        if video:
            try:
                from youtube_transcript_api import YouTubeTranscriptApi
                transcript=YouTubeTranscriptApi().fetch(video)
                lines=[getattr(x,"text","") for x in transcript]
                spoken=" ".join(x.strip() for x in lines if x and x.strip())
                if spoken:
                    body=spoken
                    kind="video_transcript"
                    transcript_status="available"
                    transcript_count+=1
            except Exception:
                transcript_errors+=1
        row=make_item(person,"youtube",account.get("handle",""),body,url,published,video,kind)
        if row:
            row["video_title"]=title
            row["transcript_status"]=transcript_status
            found.append(row)
    return found,{"platform":"youtube","account":account.get("handle",""),"ok":True,"status":"ok","items":len(found),"transcripts":transcript_count,"transcript_unavailable":transcript_errors}

def main():
    config=read(CONFIG,{"people":[]}); old=read(OUTPUT,{})
    old_items=old.get("items") or []; known={x.get("id") for x in old_items}
    statuses=[]; jobs=[]; errors=[]; since_ids=dict(old.get("x_since_ids") or {})
    for person in config.get("people",[]):
        for account in person.get("accounts",[]):
            platform=account.get("platform"); verification=account.get("verification","")
            if verification=="needs-manual-confirmation":
                statuses.append({"person":person["name"],"platform":platform,"account":account.get("handle"),
                                 "ok":False,"status":"needs_manual_confirmation","items":0}); continue
            if platform=="x": jobs.append((collect_x,(person,account,old)))
            elif platform=="bluesky": jobs.append((collect_bluesky,(person,account,{x.get("id") for x in old_items if x.get("platform")=="bluesky" and x.get("person_id")==person["id"]})))
            elif platform=="telegram": jobs.append((collect_telegram,(person,account)))
            elif platform=="youtube": jobs.append((collect_youtube,(person,account,{x.get("id") for x in old_items if x.get("platform")=="youtube" and x.get("person_id")==person["id"]})))
            else: statuses.append({"person":person["name"],"platform":platform,"account":account.get("handle"),
                                    "ok":False,"status":"requires_platform_access","items":0})
    def run(job):
        fn,args=job
        person=args[0]
        account=args[1]
        platform=account.get("platform","unknown")
        handle=account.get("handle","")
        try: return fn(*args)
        except HTTPError as exc:
            state="unauthorized" if exc.code==401 else ("forbidden" if exc.code==403 else "http_error")
            return [],{"person":person.get("name"),"platform":platform,"account":handle,"ok":False,
                       "status":state,"http_status":exc.code,"items":0,"error":"Platform API returned HTTP "+str(exc.code)}
        except Exception as exc:
            return [],{"person":person.get("name"),"platform":platform,"account":handle,"ok":False,
                       "status":"error","items":0,"error":str(exc)[:220]}
    with ThreadPoolExecutor(max_workers=6) as pool: results=list(pool.map(run,jobs))
    gathered=[]
    for rows,status in results:
        gathered.extend(rows); statuses.append(status)
        if status.get("status")=="ok" and status.get("platform")=="x" and status.get("newest_id"):
            since_ids[status["account"]]=status["newest_id"]
        if not status.get("ok"): errors.append(status)
    merged={x.get("id"):x for x in old_items if x.get("id")}
    for row in gathered:
        if row.get("id") not in known: merged[row["id"]]=row
    all_items=sorted(merged.values(),key=lambda x:x.get("published_at") or x.get("collected_at") or "",reverse=True)
    x_failures=[x for x in statuses if x.get("platform")=="x" and not x.get("ok")]
    x_token=os.getenv("X_BEARER_TOKEN","").strip()
    x_state="token_rejected" if any(x.get("status")=="unauthorized" for x in x_failures) else ("needs_token" if not x_token else "ready")
    bluesky_accounts=[a for p in config.get("people",[]) for a in p.get("accounts",[]) if a.get("platform")=="bluesky"]
    youtube_statuses=[x for x in statuses if x.get("platform")=="youtube"]
    bluesky_state="ready" if bluesky_accounts else "not_configured"
    youtube_state=("ready" if any(x.get("ok") for x in youtube_statuses)
                   else ("error" if youtube_statuses else "channel_ids_needed"))
    youtube_detail=("حداقل یک خوراک کانال عمومی با موفقیت دریافت شد."
                    if youtube_state=="ready" else
                    ("شناسه‌ها ثبت شده‌اند، اما دریافت خوراک ناموفق بوده است: "+
                     "; ".join(str(x.get("http_status") or x.get("status")) for x in youtube_statuses[:4])
                     if youtube_statuses else "شناسه کانال‌های رسمی باید در فهرست ثبت شود."))
    platforms=[
      {"platform":"x","status":x_state,"detail":"API رسمی X؛ recent search دارای پنجره زمانی و سهمیه است. در صورت HTTP 401 توکن باید در تنظیمات GitHub اصلاح شود."},
      {"platform":"bluesky","status":bluesky_state,"detail":"خوراک عمومی Bluesky فقط پس از ثبت شناسه حساب‌های تأییدشده قابل پایش است." if not bluesky_accounts else "خوراک عمومی حساب‌های ثبت‌شده."},
      {"platform":"telegram","status":"ready","detail":"پیش‌نمایش عمومی کانال‌ها؛ بهترین تلاش."},
      {"platform":"truth_social","status":"requires_licensed_access","detail":"نیازمند Truth API یا ارائه‌دهنده دارای مجوز و مستندات رسمی."},
      {"platform":"threads","status":"requires_meta_review","detail":"نیازمند مجوز کشف پروفایل عمومی و توکن تأییدشده Meta."},
      {"platform":"instagram","status":"limited","detail":"API عمومی برای پایش نامحدود حساب‌های دلخواه وجود ندارد."},
      {"platform":"facebook","status":"limited","detail":"دسترسی به محتوای صفحات تابع مجوزهای Meta است."},
      {"platform":"youtube","status":youtube_state,"detail":youtube_detail},
      {"platform":"tiktok","status":"limited","detail":"API پژوهشی/تجاری محدود و نیازمند تأیید است."}
    ]
    payload={"updated":now(),"items":all_items[:5000],"accounts":statuses,"platforms":platforms,
             "errors":errors,"x_since_ids":since_ids,
             "coverage_note":"فقط محتوای عمومی قابل‌دسترسی از APIها و صفحات عمومی ثبت می‌شود. پوشش صددرصدی همه شبکه‌ها بدون دسترسی رسمی هر پلتفرم قابل تضمین نیست."}
    OUTPUT.write_text(json.dumps(payload,ensure_ascii=False,indent=2),encoding="utf-8")
    print("Social posts retained:",len(payload["items"]),"accounts checked:",len(statuses),"errors:",len(errors))

if __name__=="__main__": main()
