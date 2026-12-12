# Radar Khabar — Windows Desktop
A separate Windows desktop client for Radar Khabar. It does not modify the Android app or the website's main branch.

## Current implementation stage
- WPF desktop shell targeting Windows 10/11 x64.
- Embedded Microsoft Edge WebView2 to display the deployed Radar website.
- Persian RTL window chrome and Radar visual identity.
- Single-file self-contained publish configuration.
- The SVG icon source is included. The CI workflow converts it to an ICO before building.

## Important validation gates
The website URL must return a successful response and all required sections must load before this client can be called functional. The build pipeline checks compilation and publishes an installable package candidate; real Windows installation, upgrade, offline/network failure, and section-by-section tests remain release gates. No release is published automatically.
