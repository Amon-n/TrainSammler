# Teststrategie (`docs/testing/`)

## 1. Aktueller Stand (iOS 2.1)

- **Reguläre Unit- & Integrationstests (`ios/trainSammlerTests/`):**
  - `CatalogAndMigrationTests`: Katalogintegrität, Idempotenz, persistente SQLite-Migration vom v2.0-Schema (inkl. `BR 423 / 430` & verwaisten v2.0-Sichtungen), UUID-Erhalt, Backup-v2-Roundtrip.
  - `BackupServiceTests`: v1-Import, v2-Roundtrip inkl. Titelbildern & offener Sichtungen, dangling Legacy-Cover, leeres `photoBase64`, doppelte UUIDs, atomarer Rollback.
  - `LocationManagerTests`: Bahnhof-A→B-Verhalten, fehlgeschlagene/langsame Ortung, Offline-Geocoding, Race Conditions, `maxValidLocationAge`, Berechtigungsentzug, manueller Override.
  - `SpottingServiceAndCoverTests`: Cover-Validierung, unbestimmte Sichtungen (0 XP), Legacy-Klärung, XP-/Tz-Bonus, Unassign-Semantik, Thumbnail-Cache-Invalidierung.
  - `StatsAndSearchTests`: Alle 14 Achievements, `BR 605`-DMU-Ausschluss, Fortschritt, erweiterte Token-AND-Suche.
  - `VisualReviewExportTests`: Normalerweise übersprungen (nur bei `TRAINSAMMLER_EXPORT_REVIEW_PNGS=1`).
- **DB-Bingo-Verifikation (`scripts/ios/bingo-check/main.swift`):** 6 Kombinationen (`3/4/5 × Chaos false/true`) à 1.000 Bretter und Feldtausche.

### Ausführung (iOS lokal)

```bash
swiftc -module-cache-path /tmp/clang-module-cache \
  ios/Models/BingoItem.swift scripts/ios/bingo-check/main.swift -o /tmp/bingo-check \
  && /tmp/bingo-check

xcodebuild test -project ios/trainSammler.xcodeproj -scheme trainSammler \
  -destination "platform=macOS,variant=Designed for iPad" \
  -derivedDataPath /tmp/trainsammler_dd
```

## 2. Geplant (Phase B & Android)

- **Golden Test Fixtures (`shared/fixtures/`):** Identische Eingabe-/Erwartungsdateien für XP, Tz-Normalisierung, Achievements, Suche, `BR 423 / 430`-Migration und Backup v2/v1 (siehe [SHARED_DATA_SPECIFICATION.md](../architecture/SHARED_DATA_SPECIFICATION.md)).
- **Android-Tests (`android/app/src/test/`):** JVM-Unit-Tests (JUnit, Turbine, Coroutines Test, Robolectric) inkl. 6.000 Bingo-Bretter-Prüfung und Backup-Streaming/Rollback.
- **Schema- & Asset-Validierung (`ci-shared.yml`):** JSON-Schemas, ID-Eindeutigkeit, Lizenz-Allowlist, `ATTRIBUTION.md`-Drift und Sync-Check.

## 3. Manuelle Geräte-Checkliste (iPhone / später Android)

- [ ] Echtes App-Upgrade über Vorversion (Sichtungen, Fotos, Notizen, Tz, XP, Achievements, Bingo-Historie & laufende Runde erhalten).
- [ ] `BR 423 / 430`-Altbestand schrittweise im Logbuch zuordnen.
- [ ] Live-GPS bei Ortswechsel (Bahnhof A → B), Tunnel/Flugmodus, manueller Override & entzogene Berechtigung.
- [ ] Kamera & Mediathek (inkl. „später bestimmen“ mit 0 XP), Titelbild setzen/entfernen/löschen.
- [ ] Train-Dex bis zur 50. Karte scrollen (Light & Dark Mode, kleines Display, große Schriftgröße).
- [ ] Share-Cards (Fahrkarte & Bingo) über System-Share-Sheet teilen.
- [ ] Backup-Export und -Reimport über die System-Dateiverwaltung (0 Duplikate).
- [ ] DB-Bingo in 3×3, 4×4 und 5×5 inkl. Feldtausch und Archiv.
- [ ] VoiceOver / TalkBack-Kurzdurchlauf durch alle 5 Tabs.
