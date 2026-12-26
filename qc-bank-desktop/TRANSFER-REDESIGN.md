# QC BANK — Transfer redesign and acceptance checklist

This document defines the requested Android ↔ Windows transfer behavior. It is a target specification, not a claim that the features below are already implemented.

## Bluetooth-only transfer implementation status (first integration)
- Android exposes a dedicated Bluetooth transfer action. Sending creates a complete .qcbak archive with the existing integrity checks and opens Android's system share flow so the user can select Bluetooth.
- Android receiving uses the existing backup-file picker and safe additive merge confirmation after the file has arrived through the OS Bluetooth receiver.
- Windows exposes a Bluetooth transfer action that opens the built-in Windows Bluetooth File Transfer wizard (fsquirt.exe) for Send files / Receive files. Received archives are then imported through the existing reviewed merge flow.
- This path does not use Wi-Fi, hotspot, IP address, internet, or a cloud relay.
- This is a first OS-assisted Bluetooth file-transfer path, not yet a fully embedded SHAREit-style radio discovery/RFCOMM session. Pairing and the actual Bluetooth link are handled by Android/Windows; in-app peer discovery, live speed/ETA, resumable chunk transport, and automatic receive-to-merge remain future work and require physical device testing.

## Product behavior
- SHAREit-like Send / Receive flow on Android and Windows.
- Discover nearby QC BANK peers automatically while the transfer screen is open.
- Do not ask the user to read, copy, display, or type an IP address, port, subnet, or URL.
- Prefer Wi-Fi Direct / OS-supported local peer connectivity when available; if unsupported, use a clearly explained supported fallback. Do not silently require internet or a cloud relay.
- If hotspot creation is needed, request OS permission and explain the action before enabling it. Never turn on hotspot or change network settings without the user's consent.
- Both sides identify the peer and explicitly accept the incoming session before data moves.
- Both Android and Windows can send and receive.
- Show peer name, transfer direction, selected items, file count, total bytes, progress, throughput, elapsed time, estimated remaining time, and per-file status.
- Permit cancellation without corrupting the source or destination.
- Resume interrupted transfers where the transport and persisted transfer manifest allow it; verify already received chunks before skipping them.
- Verify file length and SHA-256 before committing received data.
- Produce a final report with selected, discovered, attempted, successful, failed, skipped, and duplicate counts. Never silently omit files.
- Keep local-only transfer available without an account, internet service, or cloud storage.

## Data selection and synchronization
- Support full QC BANK backup and user-selected folders / subfolders / records / images.
- Include database records, folder hierarchy, descriptions, marked state, journal/history, calendar data, templates, and QR image assets where present.
- Use a versioned transfer manifest with stable record identity, relative paths, file sizes, and hashes.
- Additive merge must not silently delete destination records.
- Detect concurrent edits and present a conflict review instead of silently overwriting either side.
- Propagate deletions only through an explicit, reviewable tombstone/conflict workflow; never infer deletion from a missing file.
- Before applying a merge, show a preview and require confirmation. Provide cancel with no destination changes.
- Create a safety backup before destructive restore/replace operations and support rollback on failure.

## QR / barcode duplicate handling
- Search the entire archive, including nested folders, for duplicate values/identities.
- Show every matching location and the existing record metadata.
- Compare incoming and existing values, title, description, format, image, and folder.
- Offer explicit actions (keep both, skip incoming, or move/replace after review); do not silently overwrite.
- For a move, preserve history/metadata, commit the new location transactionally, and remove the old location only after the destination is safely saved.
- Display a review screen and require explicit confirmation before applying changes.

## Photo and archive integrity
- Reconcile selected count against discovered, processed, transferred, and verified counts.
- Report each failure with filename and reason.
- Verify that source and destination manifests match; do not report success if any selected file is unaccounted for.
- Test large archives, many small images, duplicate filenames in different folders, unreadable files, locked files, low storage, cancellation, and mid-transfer disconnects.

## Windows scanner and parity
- Keep the Windows webcam QR/barcode scanner accessible in the desktop app.
- Scan with the built-in camera, allow device selection when multiple cameras exist, and support QR plus common barcode formats.
- Preview detected results and let the user select which records to save.
- Keep scanner behavior portrait-independent and usable with ordinary laptop webcams; camera controls must only be shown when supported.
- Preserve all existing desktop parity features and keep Android and Windows database/backup formats compatible.

## Security and privacy
- Pairing is temporary and scoped to the current session.
- Validate peer/session identity and protect against accidental connections to the wrong device.
- Use authenticated transport and encryption where supported by the selected OS transport.
- Validate archive paths to prevent path traversal and reject malformed or oversized manifests/files.
- Never expose IP addresses as a required user workflow.
- Do not start discovery, hotspot, or transfer services indefinitely in the background; stop them when the session ends.

## Required verification before calling this complete
- Android ↔ Windows, both directions, on a shared Wi-Fi network without manual IP entry.
- Android ↔ Windows when the devices are not already on the same Wi-Fi network, including consent-based hotspot / Wi-Fi Direct behavior where supported.
- Android ↔ Android and Windows ↔ Windows if supported by the chosen protocol.
- Pairing accept / reject, wrong peer, duplicate session, cancellation, app pause/resume, and permission denial.
- Small and large archives, image-heavy archives, nested folders, non-ASCII/Persian names, and duplicate filenames.
- Forced disconnect and resume; hash mismatch; disk-full and file-access errors.
- Exact count reconciliation and no unapproved overwrite/delete.
- Windows Release build and Android Release build, plus runtime tests on actual devices.
- Keep all work on this isolated QC BANK branch. Do not merge to `main`, publish a release, or alter Radar Khabar without explicit user approval.
