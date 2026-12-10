# QC BANK Desktop — Android feature parity

This checklist tracks desktop-native equivalents of the Android QC BANK features.
Work stays on `feature/qc-bank-desktop-sync`; do not merge or publish a release without the user's explicit approval.

## Existing desktop foundation
- [x] Local SQLite archive and folder list
- [x] Add/edit/delete QR and barcode records
- [x] Search by name, value, description, and folder
- [x] Mark a record
- [x] Backup export and additive merge import
- [x] Wi-Fi backup sync with temporary four-digit pairing code
- [x] Self-contained Windows installer with WPF runtime files
- [ ] Runtime verification on the user's Windows 11 PC

## Feature parity backlog
### 1. Folder and record management
- [x] Rename folders with descendant path migration; delete only empty folders safely; create nested paths (hierarchical tree rendering remains pending)
- [ ] Move records between folders and bulk select/delete/mark
- [x] Record edit history and view previous values (restore previous versions remains pending)
- [ ] Duplicate folder/template trees

### 2. Scan and code images
- [ ] Webcam QR/barcode scanner with format selection and flash/device controls where supported
- [ ] Scan a single image and batch scan a selected folder
- [ ] Review detected codes, select which to save, and show a scan report
- [ ] Generate QR/barcode previews, zoom, save PNG, copy/share image

### 3. Templates and journal
- [ ] Bank template CRUD, manual entry, scan individual template items
- [x] Dated journal entries with optional link to the selected record (folder-specific filtering remains pending)

### 4. Calendar
- [ ] Persian calendar view and event CRUD
- [ ] Persian/Gregorian date conversion and date utilities

### 5. Backup and transfer
- [x] Export full backup and additive merge
- [ ] Full restore is implemented with pre-restore safety backup, database hash/SQLite integrity validation, and rollback on failure; build and runtime validation pending
- [x] Daily automatic backups with 30-day retention
- [ ] Image restore and manifest/hash validation are implemented; build and runtime validation pending
- [ ] Wi-Fi sync conflict handling and transfer report

### 6. Security, settings, and desktop utilities
- [ ] Password lock and Windows Hello where available
- [ ] Light/dark appearance and language settings
- [ ] Native Windows System Tray behavior, restore-window and exit actions are implemented; build/runtime validation pending
- [x] Safe in-app update flow with SHA256 verification, backup-before-install, and startup update check (release publishing still pending)

## Release/update blocker found (2026-12-10)
The desktop updater only accepts GitHub Releases whose tag begins with
`qc-bank-desktop-v` and which contain both
`QC-BANK-Desktop-Setup.exe` and `QC-BANK-Desktop-Setup.exe.sha256`.
The repository currently has **no** matching desktop release. Therefore the
updater has no valid desktop package to discover or install. Android/QC-Man
releases are intentionally ignored. A successful Actions build artifact alone
is not a published desktop release and cannot satisfy this updater.

To enable updates after a reviewed build, publish a tag such as
`qc-bank-desktop-v1.0.3` on the reviewed desktop branch. The workflow then
creates/updates that release with the installer and checksum. Do not tag or
publish until the user approves the release.
