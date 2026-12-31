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

## 3. Android-Tests & CI (WP4 `6aba376`, WP5 `d82dea9` & WP6a `df9d726` gemerged; WP6b auf `feature/android-spotting-logbook`)

- **JVM-, Robolectric-, Compose-UI-, Golden-, Bingo- & Integrationstests (`android/app/src/test/kotlin/de/amon/trainsammler/` — insgesamt **207 Tests über 37 Suiten: 183 im Standardlauf ausgeführt, 24 opt-in `ScreenshotExportTest` übersprungen, 0 Fehler**):**
  - **WP4-Basis (6 Suiten, 18 Tests):** `SharedResourceLoaderTest` (12), `GeneratedAssetsExclusionTest` (1), `DesignTokensParsingTest` (1), `SharedCatalogRepositoryTest` (1), `CatalogViewModelTest` (2), `TopLevelDestinationTest` (1).
  - **`data` (4 Suiten, 27 Tests, echtes Room-SQLite via Robolectric SDK 34):** `DatabaseAndSeederTest` (7: DB-Init, FKs, idempotentes Seeding mit Änderungsprüfung, Legacy-Platzhalter, Restart-Persistenz, Rollback, 550 Sichtungen & parallele Coroutine-Writes), `SpottingAndBingoRepositoryTest` (11: Identify-Flow, 2-Schritt-Legacy-423/430-Bereinigung, atomarer Foto-Tausch/Rollback mit eindeutigen Dateinamen, Unassign/Orphan, Cover-Validierung, Bingo-Archiv & Draft-Cleanup, Nicht-JPEG-/Rollback-Schutz, Coroutine-Cancellation & paralleles `reconcileOrphanPhotos`, deterministischer Post-Commit-Dispatcher-Cancellation-Test mit FIFO-Barriere, Negativtest für Barriere-Timeout ohne Hang, deterministischer Post-Commit-/Ambiguous-Commit-Exception-Test, GPS-Sanitisierung), `PhotoFileStoreTest` (6: Sanitierung, atomares Staging, `Missing`/`Corrupted`, JPEG-Header-Pflicht, Transaktionsreservierung, Orphan-Cleanup, Batch-Hooks), `BingoPreferencesStoreTest` (3: DataStore mit Standard-Raster `3`, Singleton-Garantie pro Datei & InMemory).
  - **`domain` (5 Suiten, 29 Tests, reine JVM):** `TzAndUuidNormalizerTest` (5), `SpottingXpCalculatorTest` (6), `StatsAndProgressCalculatorTest` (7), `TrainCatalogSearchTest` (3 inkl. `ß`/`ẞ`→`ss`-Folding), `BackupCompatibilityMapperTest` (8 inkl. gültiger Legacy-Cover-Wiederherstellung & Nicht-JPEG-Base64-Ablehnung).
  - **`bingo` (3 Suiten, 22 Tests):** `BingoBoardGeneratorTest` (10), `BingoGameEngineTest` (10), `BingoInvariantsTest` (2 — prüft `shared/fixtures/bingo/bingo_invariants.json`, alle 240 Ereignisse, bijektive 8-Icon-Map + Joker `star.fill` sowie **6 Konfigurationen (`{3,4,5} × {realistic, chaos}`) × 1.000 generierte Bretter + Einzel-Feld-Tausche**).
  - **`golden` (2 Suiten, 12 Tests, dynamisch aus `shared/fixtures/` geparst):**
    - `GoldenFixturesG01ToG11Test` (11 — **G01–G11** inkl. echtem Room-SQLite für G05–G08).
    - `GoldenFixtureG12CompatibilityTest` (1 — **G12 *teilweise* / WP5-Fundament**: alle 4 Backup-JSONs + `g12_expected.json` über `BackupCompatibilityMapper`, atomare Room-`withTransaction`, `PhotoFileStore.stageBatch`/`commitBatch`/`rollbackBatch`, `BingoRepository` & Reimport-Idempotenz; vollständiger SAF-Export/-Import folgt in WP7).
  - **`integration` (1 Suite, 1 Test):** `AppContainerIntegrationTest` (1 — End-to-End-Verdrahtung von DB, Seeder, Repositories, `PhotoFileStore`, DataStore, `BingoGameEngine`, `StatsCalculator` & `TrainCatalogSearch`).
- **WP6a-Tests (10 neue/erweiterte Suiten + WP5-Barriere-Fix):**
  - `CatalogViewModelTest` (9), `TopLevelDestinationTest` (3), `TrainCoverResolverTest` (6), `AppStartupInitializerTest` (4), `TrainSammlerApplicationStartupTest` (1 — realer Manifest-/Application-/MainActivity-Start ohne `Application::class`-Mock), `TrainDexPreferencesStoreTest` (4), `TrainDetailViewModelTest` (2 inkl. Titelbild-Toggle), `TrainDexComposeUiTest` (4 inkl. Kategorie-Autoscroll & Spezial-Fortschritt), `TrainDetailComposeUiTest` (1), `AppNavigationComposeUiTest` (1 — vollständige `TrainSammlerApp`-Navigation inkl. `SpottingRoute`-Backstack-Abbau & Detail-Chrome).
  - **WP5-Testkorrektur (`SpottingAndBingoRepositoryTest.photoIntegrity_postCommitCancellationOnDispatcherSwitch_neverDeletesCommittedPhoto`):** Deterministische FIFO-Barriere mit getrennten `queryExecutor`/`gatedTransactionExecutor`-Instanzen gegen Rooms `UNDECIDED -> RESUMED`-Fast-Path sowie `finally`-Garantie und Timeout-Selbsttest gegen Hangs bei Infrastrukturfehlern.
  - **Opt-in Screenshots (`ScreenshotExportTest`, `-Dtrainsammler.exportScreenshotsDir=...`):** **24/24 ausgeführt** über Robolectric 4.16.1 Native Graphics (`view.rootView.draw(Canvas(bitmap))`), inklusive der 13 WP6a-Screenshots sowie aller **11 WP6b-Screenshots** (`quick_spot_sheet`, `spotting_with_photo`, `spotting_without_photo`, `spotting_unidentified`, `logbook_list`, `logbook_filter_unidentified`, `spotting_detail`, `spotting_edit`, `logbook_empty`, `logbook_dark`, `logbook_large_font`). Hinweis: Im Standardlauf und in CI werden diese 24 Tests regulär übersprungen.
- **WP6b-Tests (9 neue/erweiterte Suiten inkl. unabhängiger Senior-Review-Regressionstests aus `06`):** `SpottingImageProcessorTest` (9 inkl. `excludedPaths`-Schutz aktiver Entwurfsfotos > 1 Stunde), `SpottingLocationProviderTest` (8 inkl. Nachweis `placeName == null` ohne externes Reverse Geocoding), `SpottingViewModelTest` (10 inkl. Schutz vor stillschweigendem Fotoverlust, verspäteten Standort-/Berechtigungsantworten, iOS-Parität unbestimmter Sichtungen, `excludedPaths`-Init-Schutz & Single-Fire-`SaveFeedback`), `LogbookViewModelTest` (3 inkl. `LogbookFilter.LEGACY`, `SavedStateHandle`-Wiederherstellung & Rückfall auf `ALL`), `SpottingDetailViewModelTest` (5 inkl. Validierung beim Aufheben der Zugzuordnung ohne Foto/Notiz, Prozess-Tod während externer Kamera-Aufnahme im Bearbeiten-Modus & Erhalt historischer Tz-Nummern bei v2.0-Altsichtungen), `QuickSpotAndSpottingComposeUiTest` (3), `LogbookAndDetailComposeUiTest` (4 inkl. `Altbestand`-Chip, 48-dp-Zuordnen-Button & `BR 423 / 430`-Schnellauswahl), `TopLevelDestinationTest` (3), `AppNavigationComposeUiTest` (1).
- **Instrumentierte Room-Tests (`android/app/src/androidTest/`):** `TrainSammlerDatabaseInstrumentedTest.kt` angelegt und via `:app:compileDebugAndroidTestKotlin` erfolgreich kompiliert (**lokal nicht ausgeführt** — kein Gerät/Emulator).
- **Android Lint & Dynamische APK-Prüfung:** `:app:lintDebug` (**0 Fehler, 27 reine Dependency-Versionshinweise, 0 Projektcode-Warnungen**: `GradleDependency`: 17, `NewerVersionAvailable`: 8, `AndroidGradlePluginVersion`: 2), `scripts/android/test_verify_apk.py` (**10/10 bestanden**) sowie `scripts/android/verify_apk.py` (`aapt2` 36.0.0: `app-debug.apk` **47.587.646 Bytes**, `app-release-unsigned.apk` **35.166.573 Bytes**, jeweils **112/112 `assets/shared/`-Dateien** SHA-256-identisch, 0 Schemas/Fixtures/Docs/Secrets, ausschließlich `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, `ACCESS_COARSE_LOCATION` und `ACCESS_FINE_LOCATION`).
- **Android-CI (`.github/workflows/ci-android.yml`):** Pfadgefilterter Ubuntu-Workflow (JDK 17, `validate_shared.py`, `sync_assets.py --check`, Wrapper Validation, `:app:testDebugUnitTest`, `:app:lintDebug`, Debug-/Release-Build, `test_verify_apk.py`, `verify_apk.py`) mit Gate-Job **`Android CI Gate`**. Echte GitHub-Actions-Läufe für `feature/android-spotting-logbook` erfolgen erst nach Push/PR.
- **Geplant ab WP6c/WP7:** Statistiken & Einstellungen (WP6c), SAF-Backup-v2/v1-Export/-Import (Vollabdeckung G12 in WP7), Karte (WP8) sowie physische Geräteabnahme (inkl. Kamera, GPS, Photo Picker, TalkBack & echter Scroll-Performance).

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
