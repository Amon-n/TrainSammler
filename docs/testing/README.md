# Teststrategie (`docs/testing/`)

## 1. Shared-Validierung & Tooling-Tests (Phase B, `feature/shared-catalog`)

Alle gemeinsamen Daten, Schemas, Assets und Sync-Ergebnisse werden ohne externe Abhängigkeiten (reine Python-3.10+-Standardbibliothek) geprüft:

- **`scripts/shared/validate_shared.py`:** Prüft JSON-Schemas (Draft 2020-12), ID-Eindeutigkeit, Referenzen, JPEG-Integrität, SHA-256-Summen, Lizenz-Allowlist & NC/ND-Ausschluss, `focalPoint`-Grenzen, `iconKey`-Maps, Bingo-Quoten sowie die Fixtures unter `shared/fixtures/`.
- **`scripts/shared/sync_assets.py --check`:** Read-only Drift-Check gegen `ios/Assets.xcassets/`, `ATTRIBUTION.md` und `ios/SharedSyncManifest.json` (225 verwaltete Dateien).
- **`scripts/shared/test_shared_tooling.py --require-shared`:** 36 Unit- und isolierte Negativ-/Integrationstests für Validator und Sync-Tooling.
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
  - `GoldenFixturesTests.swift`: Verifiziert die gemeinsamen Golden Test Fixtures **G01–G12** sowie `shared/fixtures/bingo/bingo_invariants.json` gegen die produktive Swift-Logik (inkl. Resolver-Parität und `DataSeeder`-Validierungsschutz; 5 `shared/`-Ordnerreferenzen sind ausschließlich ins Test-Target `trainSammlerTests` eingebunden, nicht in die App).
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

- **Lokal auf dem integrierten Stand von `feature/shared-catalog`:** Siehe Abschlussbericht (alle gemeinsamen Validierungen, Sync-Idempotenz, `test_shared_tooling.py`, `bingo-check`, `xcodebuild test` und unsigned Release-Build ausgeführt).
- **GitHub Actions:** Echte `ci-shared.yml`- und `ci-ios.yml`-Läufe erfolgen erst auf GitHub nach Push/PR und werden nicht durch lokale Läufe ersetzt.

## 3. Android-Tests & CI (WP4 auf `feature/android-foundation`)

- **JVM-Unit-Tests (`android/app/src/test/kotlin/de/amon/trainsammler/`):**
  - `SharedResourceLoaderTest`: Prüft `validateAllResources()` gegen die von Gradle generierten Produktions-Assets (50 aktive Züge, 107 Fotos, 34 `focalPoint`-Overrides, 240 Bingo-Ereignisse, 5 Ränge, 14 Achievements, JPEG-Header, Ausschluss von `legacy_s_bahn_423_430`/`et_423`) sowie 6 Negativtests (fehlendes Asset, falsche `schemaVersion`, Legacy-ID in `trains[]`, Legacy-Foto in aktivem Zug, ungültiger `focalPoint`, `pendingIdentificationPoints != 0`).
  - `GeneratedAssetsExclusionTest`: Verifiziert exakt 112 Allowlist-Dateien (5 JSONs + 107 JPEGs) unter `assets/shared/` und Ausschluss von `fixtures`, `schemas`, `*.md`, Skripten und Secrets.
  - `DesignTokensParsingTest`: Verifiziert RGBA-Farbkonvertierung inklusive 8-stelliger `#RRGGBBAA`-Tokens (`legendaryGlow`, `progressTrack`, `cardPhotoScrim`), `spacing` und `radius`.
  - `SharedCatalogRepositoryTest`: Verifiziert End-to-End-Laden aller 50 Baureihen inkl. kuratierter `focalPoint`s und `file:///android_asset/`-URIs.
- **Android Lint & APK-Prüfung:** `:app:lintDebug`, `aapt2 dump badging` / `permissions` sowie Python-`zipfile`-Audit beider APKs (`app-debug.apk` & `app-release-unsigned.apk`).
- **Android-CI (`.github/workflows/ci-android.yml`):** Pfadgefilterter Ubuntu-Workflow (JDK 17, Gradle Caching, `validate_shared.py`, `sync_assets.py --check`, Wrapper Validation, Unit-Tests, Lint, Debug-/Release-Build, APK-Prüfung) mit Gate-Job **`Android CI Gate`**. Echte GitHub-Actions-Läufe erfolgen erst nach Push/PR.
- **Geplant ab WP5:** Golden Test Fixtures (`shared/fixtures/` G01–G12 & `bingo_invariants.json`), Room-Tests sowie Backup-Streaming/Rollback.

## 4. Manuelle Geräte-Checkliste (iPhone / später Android)

- [ ] Echtes App-Upgrade über Vorversion (Sichtungen, Fotos, Notizen, Tz, XP, Achievements, Bingo-Historie & laufende Runde erhalten).
- [ ] `BR 423 / 430`-Altbestand schrittweise im Logbuch zuordnen.
- [ ] Live-GPS bei Ortswechsel (Bahnhof A → B), Tunnel/Flugmodus, manueller Override & entzogene Berechtigung.
- [ ] Kamera & Mediathek (inkl. „später bestimmen“ mit 0 XP), Titelbild setzen/entfernen/löschen.
- [ ] Train-Dex bis zur 50. Karte scrollen (Light & Dark Mode, kleines Display, große Schriftgröße).
- [ ] Share-Cards (Fahrkarte & Bingo) über System-Share-Sheet teilen.
- [ ] Backup-Export und -Reimport über die System-Dateiverwaltung (0 Duplikate).
- [ ] DB-Bingo in 3×3, 4×4 und 5×5 inkl. Feldtausch und Archiv.
- [ ] VoiceOver / TalkBack-Kurzdurchlauf durch alle 5 Tabs.
