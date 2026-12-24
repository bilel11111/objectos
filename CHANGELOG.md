# Changelog

## 0.3.0 — 2026-12-23
- InventoryInsights analytics: record completeness/health %, missing-field hints
  on cards, warranty days-left badges, top room by value, possible-duplicate
  detection (same serial or brand+model+room).
- Multi-word AND search across name/brand/model/serial/room/category/notes;
  new "Incomplete" filter chip.
- Export: HTML value-by-room summary + record-health line; CSV gains
  warranty-status and completeness columns.
- 33 new unit tests (InventoryInsightsTest); run-tests.sh now compiles with
  UTF-8 into build/test-classes (no /tmp dependency).

## 0.2.1 — 2026-12-22
- New AI-generated app logo / launcher icon (512×512), replacing the old vector icon.

## 0.2.0 — 2026-12-22
- Real AI-generated artwork: hero shelf-scan + warranty shield in the app
  (home header + empty state), README banner and landing site.

## 0.1.0 — 2026-12-22
- First MVP: camera/gallery item photos, on-device ML Kit OCR pre-fill
  (brand/model/serial/price/date), inventory CRUD with rooms/categories,
  warranty + maintenance tracking with notifications, home-value dashboard,
  HTML insurance report + CSV export, sample-home demo data.
- Local-first SQLite storage, no account, no cloud.
