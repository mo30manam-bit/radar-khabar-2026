(()=>{
"use strict";
const API="https://radar-khabar-ai.mo30manam.workers.dev";
const $=id=>document.getElementById(id);
let adminToken="",videos=[],filteredVideos=[],visitorId="";
try{visitorId=localStorage.getItem("radar-visitor-id")||"";if(!visitorId){visitorId=(crypto.randomUUID?crypto.randomUUID():String(Date.now())+Math.random());localStorage.setItem("radar-visitor-id",visitorId)}}catch(_){visitorId="session-"+Math.random().toString(36).slice(2)}
const faNumber=n=>Number(n||0).toLocaleString("fa-IR");
const BUILTIN_SHORTS=[
 {
  "id": "yt-KLJxCWeYGoE",
  "url": "https://www.youtube.com/shorts/KLJxCWeYGoE",
  "provider": "youtube",
  "videoId": "KLJxCWeYGoE",
  "title": "Why the Moon Never Changes",
  "category": "فناوری",
  "source": "Mark Rober · فناوری و سرگرمی"
 },
 {
  "id": "yt-AiWkCJMvTwY",
  "url": "https://www.youtube.com/shorts/AiWkCJMvTwY",
  "provider": "youtube",
  "videoId": "AiWkCJMvTwY",
  "title": "Agent Spider Gameplay Trailer | Invincible VS",
  "category": "بازی",
  "source": "IGN · بازی و سرگرمی"
 },
 {
  "id": "yt-f0eA9zfwrRA",
  "url": "https://www.youtube.com/shorts/f0eA9zfwrRA",
  "provider": "youtube",
  "videoId": "f0eA9zfwrRA",
  "title": "State of Decay 3 Early Access Release Date Reveal Trailer",
  "category": "بازی",
  "source": "IGN · بازی و سرگرمی"
 },
 {
  "id": "yt-_GN8y0nW6t0",
  "url": "https://www.youtube.com/shorts/_GN8y0nW6t0",
  "provider": "youtube",
  "videoId": "_GN8y0nW6t0",
  "title": "Fallout 76: World Pets Launch Trailer",
  "category": "بازی",
  "source": "IGN · بازی و سرگرمی"
 },
 {
  "id": "yt-kcVFp7xIuXQ",
  "url": "https://www.youtube.com/shorts/kcVFp7xIuXQ",
  "provider": "youtube",
  "videoId": "kcVFp7xIuXQ",
  "title": "Colosseum-A | Gameplay Trailer | The First Descendant",
  "category": "بازی",
  "source": "IGN · بازی و سرگرمی"
 },
 {
  "id": "yt-vXX0kjyFecU",
  "url": "https://www.youtube.com/shorts/vXX0kjyFecU",
  "provider": "youtube",
  "videoId": "vXX0kjyFecU",
  "title": "Gallipoli - Hanna Trailer | XBOX",
  "category": "بازی",
  "source": "IGN · بازی و سرگرمی"
 },
 {
  "id": "yt-_MIrm5ybsIg",
  "url": "https://www.youtube.com/shorts/_MIrm5ybsIg",
  "provider": "youtube",
  "videoId": "_MIrm5ybsIg",
  "title": "Jensen Huang makes surprise appearance at Nvidia conference. #BBCNews",
  "category": "عمومی",
  "source": "BBC News"
 },
 {
  "id": "yt-K1ZJsOBH1EU",
  "url": "https://www.youtube.com/shorts/K1ZJsOBH1EU",
  "provider": "youtube",
  "videoId": "K1ZJsOBH1EU",
  "title": "رییس ستاد و معاون هماهنگ‌کننده ارتش: آماده جنگ هستیم",
  "category": "عمومی",
  "source": "Iran International"
 }
];

const safe=s=>String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
async function api(path,options={}){const headers={"Content-Type":"application/json",...(options.headers||{})};if(adminToken)headers.Authorization="Bearer "+adminToken;const r=await fetch(API+path,{...options,headers});let data={};try{data=await r.json()}catch(_){}if(!r.ok)throw Error(data.error||("HTTP "+r.status));return data}
function updateTotal(n){const el=$("total-views");if(el&&Number.isFinite(Number(n)))el.textContent=faNumber(n)}
async function loadStats(){try{const d=await api("/analytics/stats");updateTotal(d.total)}catch(_){}}
const seenViews=new Set();
async function countView(itemId,title,target){if(!itemId||seenViews.has(itemId))return;seenViews.add(itemId);try{const d=await api("/analytics/view",{method:"POST",body:JSON.stringify({itemId,title,visitorId})});if(target)target.textContent="◉ بازدید: "+faNumber(d.count);updateTotal(d.total)}catch(_){seenViews.delete(itemId)}}
function observeNewsCards(){if(!("IntersectionObserver"in window))return;const io=new IntersectionObserver(entries=>entries.forEach(entry=>{if(!entry.isIntersecting||entry.intersectionRatio<.55)return;const card=entry.target;io.unobserve(card);const id=card.dataset.viewId||"",title=card.dataset.viewTitle||"خبر";const count=card.querySelector("[data-story-views]");countView(id,title,count)}),{threshold:[.55]});document.querySelectorAll(".news-card[data-view-id]:not([data-view-observed])").forEach(card=>{card.dataset.viewObserved="1";io.observe(card)})}
function setupNewsObserver(){observeNewsCards();const mo=new MutationObserver(()=>observeNewsCards());mo.observe(document.querySelector("main")||document.body,{childList:true,subtree:true})}
function identify(url){try{const u=new URL(url);let m;if(/(^|\.)youtu\.be$|(^|\.)youtube\.com$/.test(u.hostname)){m=u.pathname.match(/\/(?:shorts|embed|live)\/([\w-]{6,})/);const id=m?.[1]||u.searchParams.get("v");if(id)return{provider:"youtube",id}}if(/(^|\.)tiktok\.com$/.test(u.hostname)){m=u.pathname.match(/\/video\/(\d+)/);if(m)return{provider:"tiktok",id:m[1]}}if(/(^|\.)instagram\.com$/.test(u.hostname)){m=u.pathname.match(/\/(?:reel|reels|p)\/([\w-]+)/);if(m)return{provider:"instagram",id:m[1]}}if(/\.mp4(?:$|\?)/i.test(u.href))return{provider:"mp4",id:u.href}}catch(_){}return null}
function embedUrl(v){if(v.provider==="youtube")return"https://www.youtube-nocookie.com/embed/"+encodeURIComponent(v.videoId)+"?autoplay=1&mute=1&playsinline=1&controls=1&rel=0";if(v.provider==="tiktok")return"https://www.tiktok.com/player/v1/"+encodeURIComponent(v.videoId)+"?autoplay=1&controls=1";if(v.provider==="instagram")return"https://www.instagram.com/reel/"+encodeURIComponent(v.videoId)+"/embed/";return""}
let shortsPage=0;
const SHORTS_PAGE_SIZE=18;
let shortsObserver=null,activeCategory="همه",activeVideoIndex=-1;
const videoModal=(()=>{
 const el=document.createElement("div");el.id="shorts-player-modal";el.className="shorts-player-modal";el.hidden=true;
 el.innerHTML='<button class="shorts-modal-close" type="button" aria-label="بستن">×</button><button class="shorts-modal-prev" type="button" aria-label="ویدیوی قبلی">‹</button><div class="shorts-modal-stage"><div class="shorts-modal-player"></div><div class="shorts-modal-caption"></div></div><button class="shorts-modal-next" type="button" aria-label="ویدیوی بعدی">›</button>';
 document.body.appendChild(el);
 el.querySelector(".shorts-modal-close").addEventListener("click",closeVideo);
 el.querySelector(".shorts-modal-prev").addEventListener("click",()=>openVideo(activeVideoIndex-1));
 el.querySelector(".shorts-modal-next").addEventListener("click",()=>openVideo(activeVideoIndex+1));
 el.addEventListener("click",e=>{if(e.target===el)closeVideo()});
 return el;
})();
function currentList(){return videos.filter(v=>activeCategory==="همه"||v.category===activeCategory)}
function renderCategories(){
 const bar=$("shorts-categories");if(!bar)return;
 const categories=["همه",...new Set(videos.map(v=>v.category||"عمومی"))];
 bar.innerHTML=categories.map(c=>'<button type="button" class="shorts-category'+(activeCategory===c?' active':'')+'" data-category="'+safe(c)+'">'+safe(c)+'</button>').join("");
 bar.querySelectorAll("button").forEach(b=>b.addEventListener("click",()=>{activeCategory=b.dataset.category;renderCategories();renderVideos()}));
}
function thumbnailFor(v){
 if(v.thumbnail)return v.thumbnail;
 if(v.provider==="youtube"&&v.videoId)return "https://i.ytimg.com/vi/"+encodeURIComponent(v.videoId)+"/hqdefault.jpg";
 return "";
}
function openVideo(index){
 const list=filteredVideos;if(!list.length)return;
 activeVideoIndex=(index+list.length)%list.length;
 const v=list[activeVideoIndex],holder=videoModal.querySelector(".shorts-modal-player");
 holder.innerHTML="";
 const provider=v.provider||"youtube";
 if(provider==="mp4"){
  const player=document.createElement("video");player.src=v.url;player.controls=true;player.autoplay=true;player.playsInline=true;player.className="shorts-modal-video";holder.appendChild(player);player.play().catch(()=>{});
 }else{
  const frame=document.createElement("iframe");frame.src=embedUrl(v);frame.title=v.title||"ویدیوی کوتاه";frame.allow="autoplay; encrypted-media; picture-in-picture; web-share";frame.allowFullscreen=true;frame.referrerPolicy="strict-origin-when-cross-origin";holder.appendChild(frame);
 }
 videoModal.querySelector(".shorts-modal-caption").textContent=(v.title||"ویدیوی کوتاه")+" · "+(v.source||provider);
 videoModal.hidden=false;document.body.classList.add("shorts-modal-open");
 countView("short:"+v.id,v.title||"ویدیوی کوتاه",null);
 videoModal.querySelector(".shorts-modal-prev").disabled=list.length<2;
 videoModal.querySelector(".shorts-modal-next").disabled=list.length<2;
}
function closeVideo(){videoModal.hidden=true;videoModal.querySelector(".shorts-modal-player").innerHTML="";document.body.classList.remove("shorts-modal-open")}
function renderVideos(reset=true){
 const root=$("shorts-feed");if(!root)return;
 const q=($("shorts-search")?.value||"").trim().toLocaleLowerCase("fa");
 filteredVideos=currentList().filter(v=>!q||[v.title,v.category,v.source,v.provider,v.url].join(" ").toLocaleLowerCase("fa").includes(q));
 if(reset){shortsPage=0;root.innerHTML=""}
 if(!filteredVideos.length){root.innerHTML='<div class="shorts-empty">'+(q?"ویدیویی با این عبارت پیدا نشد.":"فعلاً ویدیویی در این دسته نیست.")+'</div>';return}
 const batch=filteredVideos.slice(shortsPage*SHORTS_PAGE_SIZE,(shortsPage+1)*SHORTS_PAGE_SIZE);
 if(!batch.length)return;
 const html=batch.map((v,i)=>{
  const thumb=thumbnailFor(v),idx=shortsPage*SHORTS_PAGE_SIZE+i;
  return '<button type="button" class="shorts-card" data-video-index="'+idx+'" aria-label="پخش '+safe(v.title||"ویدیو")+'"><span class="shorts-thumb">'+(thumb?'<img loading="lazy" src="'+safe(thumb)+'" alt="" onerror="this.style.display=\'none\'">':'<span class="shorts-thumb-placeholder">▶</span>')+'<span class="shorts-play">▶</span><span class="shorts-duration">'+(v.duration?Math.floor(v.duration/60)+":"+String(v.duration%60).padStart(2,"0"):"SHORT")+'</span></span><span class="shorts-card-info"><strong>'+safe(v.title||"ویدیوی کوتاه")+'</strong><small>'+safe(v.source||v.provider||"منبع عمومی")+'</small></span></button>';
 }).join("");
 root.insertAdjacentHTML("beforeend",html);shortsPage++;
 if(shortsPage*SHORTS_PAGE_SIZE<filteredVideos.length){
  const sentinel=document.createElement("div");sentinel.className="shorts-load-more";sentinel.textContent="در حال آماده‌سازی ویدیوهای بیشتر…";root.appendChild(sentinel);
  const more=new IntersectionObserver(entries=>{if(entries.some(x=>x.isIntersecting)){more.disconnect();sentinel.remove();renderVideos(false)}},{rootMargin:"500px 0px"});
  more.observe(sentinel);
 }
}
$("shorts-feed")?.addEventListener("click",e=>{const card=e.target.closest("[data-video-index]");if(card)openVideo(Number(card.dataset.videoIndex))});
document.addEventListener("keydown",e=>{if(videoModal.hidden)return;if(e.key==="Escape")closeVideo();if(e.key==="ArrowLeft")openVideo(activeVideoIndex+1);if(e.key==="ArrowRight")openVideo(activeVideoIndex-1)});
async function loadShorts(){
 const status=$("shorts-status");
 const mergeItems=items=>{const map=new Map(videos.map(v=>[v.url,v]));(items||[]).forEach(v=>{if(v&&v.url)map.set(v.url,v)});videos=[...map.values()].sort((a,b)=>String(b.createdAt||"").localeCompare(String(a.createdAt||"")))};
 try{const response=await fetch("./data/shorts.json",{cache:"no-store",signal:AbortSignal.timeout(6000)});if(response.ok){const data=await response.json();mergeItems(data.items)}}catch(_){}
 mergeItems(BUILTIN_SHORTS);
 if(status)status.textContent=faNumber(videos.length)+" ویدیو · اکسپلور موضوعی";
 renderCategories();renderVideos();
 try{const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),5000);const response=await fetch(API+"/shorts/list",{cache:"no-store",signal:controller.signal});clearTimeout(timer);if(response.ok){const data=await response.json();mergeItems(data.items);if(status)status.textContent=faNumber(videos.length)+" ویدیو · فید به‌روز";renderCategories();renderVideos()}}
 catch(_){if(status)status.textContent=faNumber(videos.length)+" ویدیوی آماده · اتصال خودکار موقتاً در دسترس نیست"}
}
function setAdminStatus(t,error=false){const el=$("shorts-admin-status");if(el){el.textContent=t;el.style.color=error?"#d44":"var(--green)"}}
async function loadAdminStats(){const el=$("shorts-admin-stats-list");if(!el)return;try{const d=await api("/analytics/stats");updateTotal(d.total);el.innerHTML="<strong>مجموع بازدیدها: "+faNumber(d.total)+"</strong><ol>"+(d.items||[]).slice(0,10).map(x=>"<li>"+safe(x.title||"محتوای بدون عنوان")+" — "+faNumber(x.count)+" بازدید</li>").join("")+"</ol>"}catch(e){el.textContent="دریافت آمار ناموفق بود: "+e.message}}
$("shorts-search")?.addEventListener("input",()=>renderVideos());
$("shorts-admin-toggle")?.addEventListener("click",()=>{$("shorts-admin").hidden=!$("shorts-admin").hidden});
$("shorts-admin-login")?.addEventListener("click",async()=>{const p=$("shorts-admin-password")?.value||"";if(!p){setAdminStatus("رمز را وارد کن.",true);return}try{await fetch(API+"/admin/auth",{method:"POST",headers:{Authorization:"Bearer "+p,"Content-Type":"application/json"},body:"{}"}).then(async r=>{if(!r.ok)throw Error((await r.json()).error||"ورود ناموفق")});adminToken=p;$("shorts-admin-password").value="";$("shorts-admin-tools").hidden=false;setAdminStatus("ورود مدیر موفق بود.");loadAdminStats()}catch(e){adminToken="";setAdminStatus("ورود انجام نشد: "+e.message,true)}});
$("shorts-admin-refresh-stats")?.addEventListener("click",loadAdminStats);
$("shorts-add-form")?.addEventListener("submit",async e=>{e.preventDefault();if(!adminToken)return setAdminStatus("ابتدا وارد پنل مدیر شو.",true);try{await api("/admin/shorts/add",{method:"POST",body:JSON.stringify({url:$("shorts-video-url").value,title:$("shorts-video-title").value,category:$("shorts-video-category").value})});$("shorts-add-form").reset();setAdminStatus("ویدیو ثبت شد.");await loadShorts()}catch(err){setAdminStatus("ثبت ویدیو ناموفق بود: "+err.message,true)}});
$("shorts-feed-form")?.addEventListener("submit",async e=>{e.preventDefault();if(!adminToken)return setAdminStatus("ابتدا وارد پنل مدیر شو.",true);try{await api("/admin/shorts/feed",{method:"POST",body:JSON.stringify({name:$("shorts-feed-name").value,url:$("shorts-feed-url").value})});$("shorts-feed-form").reset();setAdminStatus("منبع خودکار ثبت شد؛ جمع‌آوری طبق زمان‌بندی Worker انجام می‌شود.")}catch(err){setAdminStatus("ثبت منبع ناموفق بود: "+err.message,true)}});
document.querySelector('.nav button[data-view="shorts"]')?.addEventListener("click",()=>loadShorts());
loadStats();setupNewsObserver();loadShorts();
})();
