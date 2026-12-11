# Radar Khabar — Public Political Social Monitor

This feature is isolated on branch feature/social-monitoring until reviewed.

## What it does
- Tracks configured public accounts, never private messages or private profiles.
- Stores original text, complete Persian translation, canonical permalink, publication time and collection time.
- Deduplicates posts and retains the prior archive during source outages.
- Reports per-account and per-platform health instead of claiming coverage when access is blocked.
- Current collectors: X recent-search API, Bluesky public author feed, Telegram public channel preview and YouTube public Atom feeds (after a channel ID is configured).

## Coverage limits and credentials
No public unauthenticated interface gives complete real-time access to every post on every platform.

- X: add X_BEARER_TOKEN as a GitHub Actions secret. Recent Search is limited to the last seven days and quotas depend on the API plan. The workflow polls every five minutes; this is not a real-time firehose.
- Truth Social: integrate only through Truth API or a licensed provider after credentials and the documented response schema are supplied. Do not scrape or bypass access controls.
- Threads: requires Meta app review and the appropriate public-profile discovery permission/token.
- Instagram/Facebook: requires Meta permissions and approved access to the relevant public accounts/pages; arbitrary public-profile collection is not assumed.
- TikTok: the Research API is not a general unrestricted feed API; commercial access must be approved.
- YouTube: add verified channel IDs to data/social_accounts.json.
- Bluesky: public author feeds are readable without a user token.
- Telegram: public channel previews are best-effort and may omit content types or become unavailable.

## Required secrets and external access
- X_BEARER_TOKEN: official X API bearer token.
- Meta: approved Threads public-profile discovery access; separate approved Page access for Facebook/Instagram where applicable.
- Truth Social: licensed Truth API credentials and vendor schema.
- The current translator uses the same public Google Translate endpoint style as the existing news collector. It retries and records failures; failed translations remain visibly failed.

Never commit access tokens to the repository. Add them only in GitHub Actions Secrets.

## Account verification
data/social_accounts.json is the account registry. Accounts marked needs-manual-confirmation are deliberately not collected until an official link is confirmed. Initial people: Donald Trump, Benjamin Netanyahu, Gadi Eisenkot, Scott Bessent, Marco Rubio and JD Vance. Add other political figures by adding a person and confirmed public account URLs.

## Scheduling
The workflow polls every five minutes. A post may be delayed by API indexing, rate limits, workflow queue time or translation availability. It cannot guarantee that no public post is ever missed. For genuinely real-time X coverage, X Enterprise filtered-stream access is required. GitHub scheduled workflows run from the default branch, so this workflow becomes active on its schedule only after the reviewed feature is merged to the default branch.
