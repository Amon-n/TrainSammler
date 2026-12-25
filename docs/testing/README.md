# Teststrategie (`docs/testing/`)

## 1. Shared-Validierung & Tooling-Tests (Phase B, `feature/shared-catalog`)

Alle gemeinsamen Daten, Schemas, Assets und Sync-Ergebnisse werden ohne externe Abhängigkeiten (reine Python-3.10+-Standardbibliothek) geprüft:

- **`scripts/shared/validate_shared.py`:** Prüft JSON-Schemas (Draft 2020-12), ID-Eindeutigkeit, Referenzen, JPEG-Integrität, SHA-256-Summen, Lizenz-Allowlist & NC/ND-Ausschluss, `focalPoint`-Grenzen, `iconKey`-Maps, Bingo-Quoten sowie die Fixtures unter `shared/fixtures/`.
- **`scripts/shared/sync_assets.py --check`:** Read-only Drift-Check gegen `ios/Assets.xcassets/`, `ATTRIBUTION.md` und `ios/SharedSyncManifest.json` (225 verwaltete Dateien).
- **`scripts/shared/test_shared_tooling.py --require-shared`:** 28 Unit- und isolierte Negativ-/Integrationstests für Validator und Sync-Tooling.
- **GitHub Actions (`.github/workflows/ci-shared.yml`):** Pfadgefilterter Ubuntu-Workflow (Python 3.12), führt alle drei Kommandos aus und schließt über **`Shared CI Gate`** ab.

```bash
python3 scripts/shared/validate_shared.py
python3 scripts/shared/sync_assets.py --check
python3 scripts/shared/test_shared_tooling.py --require-shared
```

## 2. iOS-Tests (`ios/trainSammlerTests/`)

- **Reguläre Unit- & Integrationstests:**
  - `CatalogAndMigrationTests`: Katalogintegrität, Idempotenz, persistente SQLite-Migration vom v2.0-Schema (inkl. `BR 423 / 430` & verwaisten v2.0-Sichtungen), UUID-Erhalt, Backup-v2-Roundtrip.
  - `BackupServiceTests`: v1-Import, v2-Roundtrip inkl. Titelbildern & offener Sichtungen, dangling Legacy-Cover, leeres `photoBase64`, doppelte UUIDs, atomarer Rollback.
  - `LocationManagerTests`: Bahnhof-A→B-Verhalten, fehlgeschlagene/langsame Ortung, Offline-Geocoding, Race Conditions, `maxValidLocationAge`, Berechtigungsentzug, manueller Override.
  - `SpottingServiceAndCoverTests`: Cover-Validierung, unbestimmte Sichtungen (0 XP), Legacy-Klärung, XP-/Tz-Bonus, Unassign-Semantik, Thumbnail-Cache-Invalidierung.
  - `StatsAndSearchTests`: Alle 14 Achievements, `BR 605`-DMU-Ausschluss, Fortschritt, erweiterte Token-AND-Suche.
  - `GoldenFixturesTests.swift` *(Wave 3 auf `feature/shared-catalog`)*: Verifiziert die gemeinsamen Golden Test Fixtures **G01–G12** sowie `shared/fixtures/bingo/bingo_invariants.json` gegen die produktive Swift-Logik. *(Hinweis: wird im parallelen QA-Arbeitspaket dieser Welle ergänzt und ist nicht in jeder Einzel-Doku-Revision bereits enthalten.)*
  - `VisualReviewExportTests`: Normalerweise übersprungen (nur bei `TRAINSAMMLER_EXPORT_REVIEW_PNGS=1`).
- **DB-Bingo-Verifikation (`scripts/ios/bingo-check/main.swift`):** 6 Kombinationen (`3/4/5 × Chaos false/true`) à 1.000 Bretter und Feldtausche.
- **GitHub Actions (`.github/workflows/ci-ios.yml`):** Pfadgefilterter macOS-Workflow (`macos-26`), führt vor dem Xcode-Build `validate_shared.py` und `sync_assets.py --check` aus und schließt über **`iOS CI Gate`** ab.

### Ausführung (iOS lokal)

```bash
swiftc -module-cache-path /tmp/clang-module-cache \
  ios/Models/BingoItem.swift scripts/ios/bingo-check/main.swift -o /tmp/bingo-check \
  && /tmp/bingo-check

xcodebuild test -project ios/trainSammler.xcodeproj -scheme trainSammler \
  -destination "platform=macOS,variant=Designed for iPad" \
  -derivedDataPath /tmp/trainsammler_dd
```

### Ehrliche Abgrenzung (Lokal vs. GitHub Actions)

- **Lokal in dieser Dokumentations-Revision ausgeführt:** `validate_shared.py` (`PASSED`), `sync_assets.py --check` (`PASSED`), `test_shared_tooling.py --require-shared` (`28/28 OK`).
- **Lokal hier *nicht* ausgeführt:** `xcodebuild test`, `bingo-check`, iOS-Simulator-Läufe.
- **GitHub Actions:** Echte `ci-shared.yml`- und `ci-ios.yml`-Läufe erfolgen erst auf GitHub nach Push/PR und werden nicht durch lokale Python-Läufe ersetzt.

## 3. Geplant (Android)

- **Android-Tests (`android/app/src/test/`):** JVM-Unit-Tests (JUnit, Turbine, Coroutines Test, Robolectric) gegen dieselben Golden Test Fixtures (`shared/fixtures/` G01–G12 & `bingo_invariants.json`) sowie Backup-Streaming/Rollback.
- **Android-CI (`ci-android.yml`):** Pfadgefiltert (`lintDebug`, `testDebugUnitTest`, `assembleDebug`) mit stabilem Gate-Job.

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
