<p align="center"><img src="docs/logo.webp" alt="App logo" width="160"></p>

<p align="center">
  <img src="docs/banner.svg" alt="ObjectOS — know what you own" width="100%">
</p>

<p align="center">
  <strong>Never lose track of what you own, what it is worth, or how to take care of it.</strong>
</p>

<p align="center">
  <img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-ff2a1a?style=flat-square">
  <img alt="Android" src="https://img.shields.io/badge/platform-Android-ffb020?style=flat-square">
  <img alt="On-device OCR" src="https://img.shields.io/badge/OCR-on--device-111111?style=flat-square">
  <img alt="No account, no cloud" src="https://img.shields.io/badge/privacy-no%20account%20%C2%B7%20no%20cloud-111111?style=flat-square">
</p>

<p align="center">
  <a href="#mvp-features-v010">Features</a> ·
  <a href="#build">Build</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#roadmap">Roadmap</a> ·
  <a href="https://bileljammazi.cv">Author</a>
</p>

ObjectOS is a local-first Android app that builds a digital inventory of everything
you own. Photograph an item — or its rating label / receipt — and on-device OCR
pre-fills brand, model, serial, price and purchase date. ObjectOS then tracks
warranty expiry, maintenance schedules and estimated value, and exports an
insurance-ready report in one tap.

| 📷 Scan | 🛡 Warranty | 📄 Export |
| :--- | :--- | :--- |
| Camera/gallery + on-device OCR pre-fill | Expiry + maintenance reminders | Insurance report (HTML/CSV) in one tap |

<p align="center">
  <img src="docs/hero.svg" alt="ObjectOS home shelf scan" width="49%">
  <img src="docs/warranty.svg" alt="ObjectOS warranty shield" width="49%">
</p>

## Features (v0.3.0)

- 📷 **Scan item** — camera or gallery photo, stored privately in the app
- 🔎 **On-device OCR** (ML Kit, bundled model, works offline) — pre-fills brand,
  model, serial number, price, currency and purchase date from labels/receipts.
  Every extracted field is a suggestion you confirm before saving.
- 🗂 **Inventory** — name, brand, model, serial, category, room, purchase date,
  price, warranty (months), maintenance interval, resale estimate, manual link, notes
- 📊 **Dashboard** — total estimated home value, warranties ending within 90 days,
  maintenance due, **record-health %**, top room by value, incomplete-record and
  possible-duplicate warnings; multi-word search (name/brand/serial/room/notes)
  + filters (All / Warranty / Maintenance / **Incomplete**)
- ✎ **Completeness tracking** — every card shows what's missing for an
  insurance-ready record (serial, photo, price…); warranty badges show days left
- 🔔 **Reminders** — daily check, notification when a warranty ends within 30 days
  or maintenance is due (survives reboot)
- 📄 **Export** — insurance/moving report as HTML (print to PDF, with value-by-room
  summary + record health) or CSV (incl. warranty status + completeness %),
  shared through any app
- 🔒 **Local-first** — SQLite on the phone, no account, no cloud, no tracking.
  Your inventory only leaves the device when you export it.

## Honest limitations

- OCR reads text; it does not yet *recognize* objects from a plain photo.
  Photograph the rating label, box or receipt for best pre-fill.
- Value estimate = your resale estimate, or straight-line depreciation over
  7 years. It is not an appraisal.
- No cloud sync, family sharing, repair marketplace or recall alerts yet —
  see [Roadmap](#roadmap).

## Build

Requirements: JDK 17+, Android SDK 34, Gradle 8.14.

```bash
export JAVA_HOME=/path/to/jdk21
export ANDROID_HOME=/path/to/android-sdk
gradle :app:assembleRelease
# APK: app/build/outputs/apk/release/app-release-unsigned.apk
```

No Gradle daemon? A manual builder does the same job (fetch pinned AARs,
merge manifests/resources, javac + d8, zipalign, apksigner):

```bash
python3 tools/build_apk.py --out objectos.apk
```

Sign with your own keystore before distributing:

```bash
apksigner sign --ks your.keystore --out objectos.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk
```

## Tests

Pure-JVM tests for the OCR parser, warranty math and exporters (no emulator):

```bash
./run-tests.sh   # OcrParser + InventoryInsights suites
```

## Architecture

```
app/src/main/java/com/bilel/objectos/
├── MainActivity.java   # dashboard, inventory, editor, camera/gallery, export UI
├── Item.java           # inventory model + warranty/maintenance/value math
├── Db.java             # SQLite storage (local-first)
├── OcrParser.java      # receipt/label text -> structured fields (unit-tested)
├── InventoryInsights.java # completeness/health/duplicates/search analytics (unit-tested)
├── Exporter.java       # CSV + HTML insurance report (unit-tested)
└── Reminders.java      # daily warranty/maintenance notifications
```

Deliberately dependency-light: AndroidX Core + ML Kit text recognition only.
UI is programmatic Views (no Compose) to keep the APK small and the code readable.

## Roadmap

- Object recognition from plain photos + product database lookup
- Receipt photo per item, manuals auto-fetch by model
- Repair mode: likely problem, parts, difficulty
- Moving mode: room-by-room lists and box labels
- Family / rental sharing, encrypted cloud sync (opt-in)
- Resale listing generator, recall alerts

## Privacy

No analytics, no ads, no account. Photos and inventory stay in app-private
storage. OCR runs fully on-device.

## License

MIT — see [LICENSE](LICENSE). Built by [Bilel Jammazi](https://bileljammazi.cv).
