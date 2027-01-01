# Radar Khabar 2026

A Persian-language newspaper-style dashboard for monitoring Iran-related news, cinema, anime, animation, sports, and video games.

## Automatic collection
- GitHub Actions runs on pushes to `main`, every 30 minutes, and manually via **Actions → Update Radar Khabar → Run workflow**.
- Collector: `scripts/collect_news.py`
- Published feed: `data/news.json`
- The collector reads public RSS/Atom feeds, filters general international news outlets for Iran-related stories, assigns dedicated categories to cinema, anime, animation, sports, and gaming feeds, removes duplicate URLs, and retains up to 500 recent items.
- Feed failures are recorded in `data/news.json`; availability depends on each publisher's public feed and network access.

## Sources
Iran-focused and Persian-language sources include Iran International, IRNA, ISNA, Mehr, Tasnim, YJC, Tabnak, KhabarOnline, Asr Iran, BBC Persian, Radio Farda, VOA Persian, and DW Persian.

International Iran monitoring includes Al Jazeera, The Guardian, BBC News, Reuters, France 24, Deutsche Welle English, and NPR. These general news feeds are filtered for Iran-related terms.

Entertainment, animation, anime, sports, and gaming sources include Variety, Deadline, The Hollywood Reporter, Anime News Network, Crunchyroll News, Animation Magazine, BBC Sport, The Guardian Sport, Sky Sports, Formula 1, IGN, Eurogamer, PC Gamer, and GameSpot. These feeds are shown in their dedicated sections.

## Editorial note
A story appearing in the dashboard is not independently verified. Always open the original source and compare coverage across outlets. RSS availability, publisher terms, and feed structures can change. This project cannot guarantee coverage of every article from every media organization.

## Short videos
- The Shorts page embeds public YouTube Shorts from the original publishers; the site does not rehost or copy their video files.
- Current catalogue: `data/shorts.json`
- Automatic collector: `scripts/collect_shorts.py`
- Refresh schedule: every 3 hours through `.github/workflows/update-shorts.yml`
- Only publicly accessible videos whose duration can be checked and is at most 180 seconds are added automatically. Publisher embedding and regional restrictions still apply.
- Users can search the catalogue in the Shorts page; owners can also add approved video links through its admin panel.

## Android app
- Android project sources are under `android/`.
- Latest signed APK: [GitHub Releases](https://github.com/mo30manam-bit/radar-khabar-2026/releases/latest/download/app-release.apk)
- Version manifest: `app-version.json`

- The Shorts feed is a separate, mixed-topic vertical video explorer. It embeds publisher-hosted YouTube videos in-page, loads five cards at a time as the viewer scrolls, and refreshes the catalogue on a three-hour schedule.
- Current public discovery sources span world news, Iranian/world affairs, technology, gaming, science, nature, sport, culture, animals and food. The catalogue grows only when publishers' public feeds contain embeddable videos of 180 seconds or less; it cannot guarantee every topic or every platform.

## Recent interface and Android adjustments (2027-01-01)
- Removed the Watch catalogue and its mobile shortcut.
- Moved Sports into the earlier navigation position, moved Flight Radar toward the end, and placed Settings last.
- Improved Open Library search by removing the restrictive language-only request and prioritizing Persian-language matches; added retry controls for temporary network failures.
- Enlarged the Android pattern-lock drawing area and widened its dialog to make the nine points easier to distinguish and connect.
