# Android (`android/`)

> **Status: WP6a — Designsystem, Navigation, Train-Dex & Zugdetailansicht umgesetzt (Branch `feature/android-core-ui`; WP4 gemerged via PR #3 `6aba376`, WP5 gemerged via PR #4 `d82dea9`).**
> Kombiniertes Train-Dex-Layout (A: Sammelraster als Standard + B: Fahrkartenliste, persistent in `train_dex_preferences`), Zugdetailansicht mit Galerie, Titelbild-Umschaltung & Bildnachweis-Sheet, 4-Tab-Navigation mit zentralem Signalrot-`+`-Button (`NavigationRail` ab 600 dp), asynchroner App-Start-Init (`ensureSeeded` → `reconcileOrphanPhotos`), WP5-Race-Condition-Testkorrektur sowie 141/141 ausgeführte Tests + 13/13 opt-in Screenshot-Exporte (inkl. vollständiger App-Shell in Light & Dark). WP6b (Sichtungserfassung & Logbuch) und WP6c (Statistiken & Einstellungen) folgen.

---

## 1. Installierte & benötigte Entwicklungswerkzeuge

Auf dem Apple-Silicon-Entwicklungsgerät (8 GB RAM, ohne Android Studio und ohne Emulator) sind folgende CLI-Komponenten eingerichtet:

| Komponente | Version / Pfad | Hinweis |
| :--- | :--- | :--- |
| JDK | **OpenJDK 17.0.21.0.2** (Homebrew `openjdk@17`) | `/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home` (JDK 24 & 26 bleiben unverändert) |
| Android SDK Root | `~/Library/Android/sdk` | Projektlokal über `android/local.properties` eingebunden (nicht im Git) |
| Command-Line Tools | `cmdline-tools/latest` (`24.0.0`, Android CLI `1.1.17205650`) | Offizielle Google-CLI (`arm64`) |
| Platform-Tools | `37.0.3` (`adb 1.0.41 / 37.0.3-16887417`) | Für physisches Android-Testgerät |
| Android SDK Platform | `platforms/android-36` (`2.0.0`) | Android 16 (API 36) |
| Build-Tools | `build-tools/36.0.0` (`aapt2 2.20-13193326`) & `35.0.0` | `35.0.0` wurde von AGP `8.13.2` als Standard automatisch nachinstalliert |
| Gradle Wrapper | **8.13** (`gradle-8.13-bin.zip`, SHA-256 verifiziert) | Projektlokal unter `android/gradlew` |
| AGP / Kotlin / KSP | **8.13.2** / **2.2.21** / **2.2.21-2.0.5** | Verwaltet über `android/gradle/libs.versions.toml` |
| Persistenz | **Room 2.7.2** (`exportSchema = true`), **DataStore Preferences 1.1.7** | Schema v1 in `android/app/schemas/` (nur `test`-Assets) |
| Test-Stack | **JUnit 4.13.2**, **Coroutines Test 1.10.2**, **Robolectric 4.16.1**, **Turbine 1.2.1**, **Compose UI Test** (BOM-managed) | `androidx.test:core-ktx 1.6.1`, `ext:junit 1.2.1`, `runner 1.6.2` |

---

## 2. Lokaler Projektstart

1. **`android/local.properties` anlegen** (bereits in `.gitignore`):
   ```properties
   sdk.dir=/Users/<dein-user>/Library/Android/sdk
   ```
2. **JDK 17 für die aktuelle Shell setzen** (keine globale Profiländerung nötig):
   ```bash
   export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
   ```
3. **Shared-Daten prüfen** (optional vor dem Build):
   ```bash
   python3 scripts/shared/validate_shared.py
   python3 scripts/shared/sync_assets.py --check
   ```

---

## 3. Build- & Test-Kommandos (ressourcenschonend, 8 GB RAM)

Alle Gradle-Aufrufe sequenziell ausführen (keine parallelen `gradle`-/`xcodebuild`-Läufe):

```bash
cd android

# Sauberer Debug- & unsignierter Release-Build inkl. Unit-Tests und Lint
./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --stacktrace

# Nur JVM-Unit-Tests
./gradlew :app:testDebugUnitTest

# Nur Android Lint
./gradlew :app:lintDebug

# Nur Debug-APK
./gradlew :app:assembleDebug

# Opt-in Screenshot-Export (Robolectric Native Graphics, ohne Emulator)
./gradlew :app:testDebugUnitTest --tests "de.amon.trainsammler.features.screenshots.ScreenshotExportTest" -Dtrainsammler.exportScreenshotsDir=/pfad/zum/ordner

# Gradle-Daemon nach Abschluss beenden (gibt RAM frei)
./gradlew --stop
```

### Konfiguration in `android/gradle.properties`

- `org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8`
- `org.gradle.workers.max=2`
- `org.gradle.parallel=false`
- `org.gradle.caching=true`
- `org.gradle.configuration-cache=true`
- `kotlin.compiler.execution.strategy=in-process`

---

## 4. Installation auf einem physischen Android-Gerät

1. Auf dem Testgerät *USB-Debugging* in den Entwickleroptionen aktivieren und per USB verbinden.
2. Verbindung prüfen:
   ```bash
   ~/Library/Android/sdk/platform-tools/adb devices
   ```
3. Debug-APK installieren:
   ```bash
   ~/Library/Android/sdk/platform-tools/adb install -r android/app/build/outputs/apk/debug/app-debug.apk
   ```
4. Starten:
   ```bash
   ~/Library/Android/sdk/platform-tools/adb shell am start -n de.amon.trainsammler.debug/de.amon.trainsammler.app.MainActivity
   ```

> **Hinweis:** Ein Android-Emulator wird auf 8-GB-RAM-Geräten bewusst nicht installiert oder gestartet.

---

## 5. Projektstruktur

```text
android/
├── AGENTS.md                 # Plattformspezifische Android-Regeln
├── README.md                 # Diese Anleitung
├── version.properties        # Zentrale Versionsquelle (versionName, versionCode) für Gradle & CI
├── build.gradle.kts          # Root-Plugin-Deklarationen
├── settings.gradle.kts       # Repository- & Moduldefinition (:app)
├── gradle.properties         # Konservative 8-GB-RAM-Gradle-Einstellungen
├── gradlew / gradlew.bat     # Offizieller Gradle Wrapper (8.13)
├── gradle/
│   ├── libs.versions.toml    # Zentraler Version Catalog
│   └── wrapper/              # gradle-wrapper.jar & gradle-wrapper.properties
└── app/
    ├── build.gradle.kts      # App-Konfiguration, KSP, Room & SyncSharedAssetsTask
    ├── proguard-rules.pro    # R8-Regeln für Release-Builds (inkl. Room keep-Regeln)
    ├── schemas/              # Exportierte Room-Schemas (Version 1, in Git versioniert, nur test-Assets)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── kotlin/de/amon/trainsammler/
        │   │   │   ├── app/              # Application, MainActivity, AppContainer, AppStartupInitializer, TrainSammlerApp
        │   │   │   ├── navigation/       # Type-safe Routes (inkl. TrainDetailRoute), TopLevelDestination, NavHost
        │   │   │   ├── designsystem/     # Theme, Tokens, Typography, Icons & Tickets/Tracks/Badges/StateViews
        │   │   │   ├── data/
        │   │   │   │   ├── local/        # TrainSammlerDatabase, Entities & DAOs (Room v1)
        │   │   │   │   ├── preferences/  # BingoPreferencesStore & TrainDexPreferencesStore (getrennte DataStores)
        │   │   │   │   ├── repository/   # SharedCatalogRepository, SpottingRepository, BingoRepository
        │   │   │   │   ├── seed/         # CatalogDataSeeder (idempotent, ohne Legacy-Waisen)
        │   │   │   │   ├── shared/       # SharedAssetSource, SharedResourceLoader, SharedResourceModels
        │   │   │   │   └── storage/      # PhotoFileStore (atomares Staging & Orphan-Cleanup)
        │   │   │   ├── domain/
        │   │   │   │   ├── model/        # Enums, CatalogTrain, SpotterFeature, LegacyTrainPlaceholder
        │   │   │   │   ├── spotting/     # TzNormalizer, UuidNormalizer, SpottingXpCalculator, Contract
        │   │   │   │   ├── stats/        # StatsCalculator, CollectionProgressCalculator, BingoStatsInput
        │   │   │   │   ├── search/       # TrainCatalogSearch (de_DE Token-AND-Suche & Sortierung)
        │   │   │   │   ├── bingo/        # BingoBoardGenerator, Evaluator, Engine, IconMapper, Contract
        │   │   │   │   └── backup/       # BackupCompatibilityMapper & DTOs (WP5-Fundament für G12)
        │   │   │   └── features/         # catalog (+ TrainCoverResolver), detail (Galerie/Sheet/Lightbox), temp: spotting, logbook, bingo, statistics
        │   └── res/                      # Adaptive Icon, Themes (Light/Dark), Strings, Backup-Regeln
        ├── androidTest/                  # Instrumentierte Room-Tests (kompiliert, lokal nicht ausgeführt)
        └── test/                         # 154 Tests (141 standardmäßig ausgeführt + 13 opt-in ScreenshotExportTest)
```

---

## 6. Deterministische Einbindung von `shared/`

Die cachebare Gradle-Task `SyncSharedAssetsTask` (`android/app/build.gradle.kts`) bindet zur Buildzeit per strikter **Allowlist** ausschließlich die benötigten Produktionsressourcen in `assets/shared/` ein:

- `shared/catalog/trains.json`
- `shared/catalog/photos.json`
- `shared/bingo/incidents.json`
- `shared/rules/gamification.json`
- `shared/design/tokens.json`
- `shared/assets/trains/*.jpg` (107 kuratierte Katalogfotos)

Es entstehen **keine** manuell zu pflegenden Kopien im Repository. Test-Fixtures (`shared/fixtures/`), Schemas (`shared/schemas/`), Dokumentation (`*.md`), Skripte und Secrets gelangen nicht ins APK.

- **Technischer Nachweis in WP4:** Der Tab **Train-Dex** lädt zur Laufzeit alle 50 aktiven Baureihen inklusive echter Fotos und kuratierter `focalPoint`-Ausschnitte offline über Coil 3 (ohne Netzwerkmodul).
- **Farbtokens:** 8-stellige Hex-Strings in `tokens.json` liegen als `#RRGGBBAA` vor; Android nutzt deshalb explizit das `rgba`-Float-Array (`ColorValueDto.toComposeColor()`).
- **WP4-Review-Absicherung:** Versionsdaten (`android/version.properties`) und APK-Inhalt/SHA-256 werden dynamisch über `scripts/android/verify_apk.py` (inkl. Negativtests in `scripts/android/test_verify_apk.py`) geprüft — ohne fest einprogrammierte Bild-/Dateianzahlen.

---

## 7. Datenschutz & Backup-Verhalten

- **Keine Berechtigungen im WP4-Manifest:** Kein `INTERNET`, `CAMERA`, `LOCATION` oder `READ_MEDIA_IMAGES`.
  - Hinweis: AndroidX Core fügt automatisch ausschließlich die interne signaturgeschützte Isolation-Berechtigung `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` hinzu.
- **Cloud Auto Backup ausgeschlossen:**
  - `android:allowBackup="false"`
  - `res/xml/backup_rules.xml` (API 26–30): alle Domains explizit unter `<exclude>`
  - `res/xml/data_extraction_rules.xml` (API 31–36): `<cloud-backup>` vollständig ausgeschlossen, `<device-transfer>` für direkte lokale Geräteübertragung (`database`, `file`, `sharedpref`) freigegeben.
- **Kein Signing Key im Repository:** Debug nutzt das lokale Android-Debug-Signing; `assembleRelease` erzeugt ausschließlich eine unsignierte APK (`app-release-unsigned.apk`).

---

## 8. Technische Schnittstellen (WP5 & WP6a → WP6b/WP6c)

### `AppContainer` (`app/AppContainer.kt`, lazy & thread-safe, kein Main-Thread-DB-I/O)
- **WP4:** `assetSource`, `resourceLoader`, `designTokens`, `suspend getValidatedBundle()`, `suspend loadSummary()`, `catalogRepository`
- **WP5 (gemerged via PR #4 `d82dea9`):**
  - `database: TrainSammlerDatabase` (Room v1, `exportSchema = true`, kein `fallbackToDestructiveMigration`)
  - `photoFileStore: PhotoFileStore` (`filesDir/spotting_photos/<uuid>.jpg`, atomares Staging & `PhotoReadResult`)
  - `catalogDataSeeder: CatalogDataSeeder` (idempotentes Seeding der 50 aktiven Baureihen ohne `custom_cover_spotting_id` zu überschreiben)
  - `spottingRepository: SpottingRepositoryContract`
  - `bingoPreferencesStore: BingoPreferencesContract` (DataStore `bingo_preferences`)
  - `bingoRepository: BingoRepositoryContract`
  - `suspend fun createBingoGameEngine(): BingoGameEngine`
- **WP6a (`feature/android-core-ui`):**
  - `applicationScope: CoroutineScope` (SupervisorJob + Dispatchers.Default)
  - `trainDexPreferencesStore: TrainDexPreferencesContract` (eigene DataStore-Datei `train_dex_preferences`, `TrainDexViewMode` Standard `GRID`)
  - `startupInitializer: AppStartupInitializer` (`Mutex`-geschützt, einmaliges `ensureSeeded()` → `reconcileOrphanPhotos(minTempAgeMs = 60_000L)`, Zustände `Idle`/`Running`/`Ready`/`Failed`, Retry nach `Failed`)

### UI-Komponenten & Einstiegspunkte für WP6b / WP6c
- **Designsystem (`designsystem/components/`):** `RailwayProgressTrack` (Doppelschiene + Schwellen + Knoten), `TrainPhotoImage` (`customCoverFile`-Fallback, `BiasAlignment`, Graustufen, `maxSizePx`), `RarityBadge`, `DiscoveryStatusBadge`, `TrainGridCard`, `TrainTicketListCard` (inkl. `HorizontalRailwayTicketShape`), `StateViews` (Loading/Empty/Error). Icons in `TrainSammlerIcons.kt`.
- **Train-Dex & Detail (`features/catalog/`, `features/detail/`):** `CatalogScreen`/`CatalogScreenContent`, `CatalogViewModel`, `TrainCoverResolver` (3-Byte-JPEG-Header-Prüfung ohne Bitmap-Caching), `TrainDetailScreen`/`TrainDetailScreenContent`, `TrainDetailViewModel`, `PhotoAttributionSheet` (`http`/`https`-geprüftes `Intent.ACTION_VIEW` ohne `INTERNET`-Berechtigung), `PhotoLightboxDialog`.
- **Hook für WP6b (Sichtungserfassung & Logbuch):** `TrainDetailScreen` bietet `onSpotTrain(catalogId: String)` und navigiert auf `SpottingRoute` (temporärer Entwicklungsscreen über den zentralen Signalrot-`+`-Button in `TrainSammlerApp` bzw. `TrainSammlerNavHost`); `LogbookScreen` ist als Tab in `TopLevelDestination` verdrahtet. WP6b bindet dort Kamera, Photo Picker, Standort, Tz-Eingabe, unbestimmte Sichtungen (0 XP), chronologische Logbuch-Liste, Nachbestimmung und `BR 423 / 430`-Altbestandsklärung an `spottingRepository` an.
- **Einstieg für WP6c (Statistiken & Einstellungen):** `StatisticsScreen` und `SettingsRoute` sind in `TrainSammlerNavHost` bzw. `TopLevelDestination` verdrahtet und nutzen `spottingRepository`, `StatsCalculator`, `SpottingXpCalculator` und `catalogRepository`.

### Zentrale Domänen- & Datenschichten
- **`SpottingRepositoryContract` (`domain/spotting/`):** `observeAllSpottings()`, `observeTrainStates()`, `ensureSeeded()`, `saveSpotting(CreateSpottingRequest)`, `saveUnidentifiedSpotting(CreateUnidentifiedSpottingRequest)`, `identifySpotting(IdentifySpottingRequest)`, `updateSpotting(UpdateSpottingRequest)`, `deleteSpotting(spottingId)`, `setCustomCover(trainCatalogId, spottingId)`, `clearCustomCover(trainCatalogId)`, `reconcileOrphanPhotos(minTempAgeMs)`. Fehler als sealed `SpottingError`.
- **`SpottingXpCalculator` (`domain/spotting/`):** Einzige XP-Berechnungsquelle (`calculateRewardForCandidate`, `calculateSpottingPointsMap`) mit `GamificationRulesDto` und deterministischem Tiebreak `(spottedAtEpochMs asc, lowercase UUID asc)`.
- **`StatsCalculator` & `CollectionProgressCalculator` (`domain/stats/`):** 5 Ränge, Level-Formel, `rankProgress`, `pointsToNextRank`, alle 14 Achievements in `gamification.json`-Reihenfolge (inkl. `regio_commuter` ohne Doppelzählung, `auf_dem_land` ohne BR 605, `nahverkehrsexperte` dynamisch), `rarestSpot`, entkoppeltes `BingoStatsInput`, `percentageInt` maximal `99` solange unvollständig.
- **`TrainCatalogSearch` (`domain/search/`):** Tokenisierte `de_DE`-AND-Suche (NFD + Strip `\p{M}` + `ß`/`ẞ`→`ss`) über alle 11 iOS-Felder sowie `filterAndSort` (`SERIES`, `RARITY`, `NAME`, `UNSPOTTED_FIRST`).
- **`BingoGameEngine` (`domain/bingo/`):** Vollständiger Lebenszyklus (`loadOrCreateGame`, `startNewGame`, `toggleCell`, `replaceSingleCell`, `finishCurrentTrip`, `discardCurrentRound`, `updateTripTitle`) inkl. 8 bijektiver Icons + Joker `star.fill` (`BingoIconMapper`).
- **`PhotoFileStore` (`data/storage/`):** Reservierungsgeschütztes Vorab-Schreiben eindeutiger Dateinamen (`allocateUniquePhotoFileName`, `preparePhotoForTransaction`, `rollbackPreparedPhoto`), `stagePhoto` / `commitStagedPhoto` / `discardStagedPhoto`, `readPhoto` (`Found`/`Missing`/`Corrupted`), `reconcileOrphans` sowie WP7-Hooks `stageBatch` / `commitBatch` / `rollbackBatch`.
- **`BackupCompatibilityMapper` (`domain/backup/`):** v1/v2-JSON-Parsing, strikte `java.util.Base64`- und JPEG-Header-Prüfung, ISO-8601 (`OffsetDateTime`), GPS-Validierung, case-insensitive UUID-Deduplizierung, `customCovers` inkl. gültiger Legacy-Cover ohne Orphan-Legacy-Einträge.

---

## 9. Verifikation & bekannte Einschränkungen (WP6a)

- **Bestätigt (lokal, OpenJDK 17):** **154 Tests gesamt (141 ausgeführt, 13 opt-in `ScreenshotExportTest` übersprungen im Standardlauf, 0 Fehler)**, **`ScreenshotExportTest` separat 13/13 ausgeführt** (Robolectric Native Graphics, echte PNG-Exports inkl. vollständiger `TrainSammlerApp`-Navigation mit Bottom-Bar & zentralem `+` in Light & Dark, Raster/Liste, Detail Light & Dark, Bildnachweis, Kategorie-Leerzustand & großer Schrift), **WP5-Post-Commit-Cancellation-Test deterministisch mit FIFO-Barriere + Timeout-Härtung**, `compileDebugAndroidTestKotlin` erfolgreich, Android Lint **0 Fehler / 26 reine Dependency-/AGP-Versionshinweise (0 Projektcode-Warnungen)**, `verify_apk.py` & `test_verify_apk.py` (7/7) bestanden (jeweils exakt 112 `assets/shared/`-Dateien, 0 Schemas/Fixtures/Docs/Secrets).
- **Noch nicht umgesetzt:** Sichtungserfassung & Logbuch (WP6b), Statistiken & Einstellungen (WP6c), DB-Bingo-UI/Share-Cards/SAF-Backup-Export/-Import (WP7), Karte (WP8) und Release-Signing (WP9).
- **Lokal nicht ausgeführt / Grenzen:** Instrumentierungslauf von `TrainSammlerDatabaseInstrumentedTest.kt` (kein Gerät/Emulator), interaktive Geräteprüfung (inkl. TalkBack, echte Gesten, Scroll-Performance auf Zielhardware) und echte GitHub-Actions-Läufe für `feature/android-core-ui`.

---

## 10. Nächste Arbeitspakete

- **WP6b:** Sichtungserfassung (Kamera, Photo Picker, Standort, manuelle Ortsangabe, Tz-Eingabe, „später bestimmen“) & Logbuch (chronologische Liste, Nachbestimmung, `BR 423 / 430`-Altbestand).
- **WP6c:** Statistiken (XP, Ränge, Kategorie-Fortschritt, 14 Achievements) & Einstellungen.
- **WP7:** DB-Bingo-UI, Share-Cards & SAF-Backup v2/v1.
- **WP8:** Karte (MapLibre + OpenFreeMap nach Datenschutzprüfung), Offline & Barrierefreiheit.
- **WP9:** Google Play Internal Testing, Signing, `release-android.yml` & Geräteabnahme.
