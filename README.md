# Radar Khabar 2026

A Persian-language newspaper-style dashboard for monitoring Iran-related news.

## Automatic collection
- GitHub Actions runs on pushes to `main`, every 30 minutes, and manually via **Actions → Update Radar Khabar → Run workflow**.
- Collector: `scripts/collect_news.py`
- Published feed: `data/news.json`
- The collector reads public RSS/Atom feeds, filters international outlets for Iran-related stories, keeps Iranian outlets' feeds in full, removes duplicate URLs, and retains up to 300 recent items.
- Feed failures are recorded in `data/news.json`; availability depends on each publisher's public feed and network access.

## Sources
Iran-focused and Persian-language sources include Iran International, IRNA, ISNA, Mehr, Tasnim, YJC, Tabnak, KhabarOnline, Asr Iran, BBC Persian, Radio Farda, VOA Persian, and DW Persian.

International monitoring includes Al Jazeera, The Guardian, BBC News, Reuters, France 24, Deutsche Welle English, and NPR. These general feeds are filtered for Iran-related terms.

## Editorial note
A story appearing in the dashboard is not independently verified. Always open the original source and compare coverage across outlets. RSS availability, publisher terms, and feed structures can change. This project cannot guarantee coverage of every article from every media organization.
