# Android (`android/`)

> **Status: WP6b — Sichtungserfassung & Logbuch umgesetzt und im unabhängigen Android Senior Review (`06`) für die Integration abgenommen (Branch `feature/android-spotting-logbook`; WP4 gemerged via PR #3 `6aba376`, WP5 gemerged via PR #4 `d82dea9`, WP6a gemerged via PR #5 `df9d726`).**
> Schnellsichtung-Bottom-Sheet + `+`-Langdruck-Kamera, System-Kamera/`FileProvider`, Photo Picker, optionaler lokaler Vordergrund-Standort (ohne automatisches Reverse Geocoding), Erfassungsformular (`SavedStateHandle`), chronologisches Logbuch (Tagesgruppen, Filter `Alle`/`Unbestimmt`/`Altbestand`, Suche, `BR 423 / 430`-Altbestand inkl. Schnellauswahl), Prozess-Tod-gesicherte Sichtungsdetails/Bearbeitung/Titelbild-Verwaltung sowie 183/183 ausgeführte Standardtests + 24/24 opt-in Screenshot-Exporte (0 Projektcode-Lint-Warnungen). Physische Gerätetests stehen vor einem Release noch aus. WP6c (Statistiken & Einstellungen) folgt.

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
        └── test/                         # 207 Tests (183 standardmäßig ausgeführt + 24 opt-in ScreenshotExportTest)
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

## 7. Datenschutz, Berechtigungen & Backup-Verhalten

- **Minimale Manifest-Berechtigungen & Datenschutzgrenzen (WP6b):**
  - Ausschließlich `ACCESS_COARSE_LOCATION` und `ACCESS_FINE_LOCATION` (optional, nur kontextbezogen im Vordergrund; keine Hintergrundstandortberechtigung).
  - **Kein automatisches Reverse Geocoding in WP6b:** `android.location.Geocoder` leitet Koordinaten auf GMS-Geräten über System-IPC an externe Netzwerk-Backends weiter, ohne dass eine reine Offline-Verarbeitung erzwungen werden kann. Deshalb ermittelt `AndroidSpottingLocationProvider` ausschließlich Koordinaten (`placeName = null`, Priorität auf Satelliten-`GPS_PROVIDER` bei `ACCESS_FINE_LOCATION`); Bahnhof/Ort wird lokal manuell eingetragen. Hinweis zur Systemgrenze: Bei `ACCESS_COARSE_LOCATION` bzw. Fallback auf `NETWORK_PROVIDER`/`FUSED_PROVIDER` richtet sich die reine Positionsbestimmung nach den vom Nutzer in Android aktivierten System-Standortdiensten.
  - System-Kamera via `ActivityResultContracts.TakePicture`, `<queries>` (`IMAGE_CAPTURE`), `<uses-feature android:name="android.hardware.camera" android:required="false" />` und `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`, `cacheDir/camera_captures/`) — **keine** `CAMERA`-Berechtigung erforderlich.
  - **Kein** `INTERNET`, `READ_MEDIA_IMAGES` oder `ACCESS_BACKGROUND_LOCATION`.
  - Hinweis: AndroidX Core fügt automatisch ausschließlich die interne signaturgeschützte Isolation-Berechtigung `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` hinzu.
- **Cloud Auto Backup ausgeschlossen:**
  - `android:allowBackup="false"`
  - `res/xml/backup_rules.xml` (API 26–30): alle Domains explizit unter `<exclude>`
  - `res/xml/data_extraction_rules.xml` (API 31–36): `<cloud-backup>` vollständig ausgeschlossen, `<device-transfer>` für direkte lokale Geräteübertragung (`database`, `file`, `sharedpref`) freigegeben.
- **Kein Signing Key im Repository:** Debug nutzt das lokale Android-Debug-Signing; `assembleRelease` erzeugt ausschließlich eine unsignierte APK (`app-release-unsigned.apk`).

---

## 8. Technische Schnittstellen (WP5, WP6a & WP6b → WP6c / WP8)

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
- **WP6a (gemerged via PR #5 `df9d726`):**
  - `applicationScope: CoroutineScope` (`SupervisorJob() + Dispatchers.IO`)
  - `trainDexPreferencesStore: TrainDexPreferencesContract` (eigene DataStore-Datei `train_dex_preferences`, `TrainDexViewMode` Standard `GRID`)
  - `startupInitializer: AppStartupInitializer` (`Mutex`-geschützt, einmaliges `ensureSeeded()` → `reconcileOrphanPhotos(minTempAgeMs = 60_000L)`, Zustände `Idle`/`Running`/`Ready`/`Failed`, Retry nach `Failed`)
- **WP6b (`feature/android-spotting-logbook`):**
  - `imageProcessor: SpottingImageProcessorContract` (`AndroidSpottingImageProcessor`: `inSampleSize`-Downsampling, `androidx.exifinterface.media.ExifInterface`, `Bitmap.scale`, max. 1.800 px / JPEG 80 %, `FileProvider` & `camera_captures/`-Bereinigung mit `excludedPaths`-Schutz aktiver Entwürfe)
  - `locationProvider: SpottingLocationProviderContract` (`AndroidSpottingLocationProvider`: `LocationManagerCompat.getCurrentLocation`, max. 180 s Alter, kein automatisches `Geocoder`-Reverse-Geocoding in WP6b, `placeName = null`)

### UI-Komponenten & Einstiegspunkte für WP6c / WP8
- **Designsystem (`designsystem/components/`):** `RailwayProgressTrack`, `TrainPhotoImage`, `RarityBadge`, `DiscoveryStatusBadge`, `TrainGridCard`, `TrainTicketListCard` (inkl. `HorizontalRailwayTicketShape`), `StateViews`. Icons in `TrainSammlerIcons.kt` (+10 WP6b-Icons: `Camera`, `Photo`, `AddPhoto`, `Location`, `Edit`, `Delete`, `HelpOutline`, `Clock`, `Tag`, `Warning`).
- **Schnellsichtung & Logbuch (`features/spotting/`, `features/logbook/`):** `QuickSpotBottomSheet`, wiederverwendbares `TrainPickerBottomSheet` (inkl. `BR 423 / 430`-Schnellauswahl), `SpottingViewModel`/`SpottingScreen` (Routen: `SpottingRoute(preselectedCatalogId, launchAction)`, `SpottingLaunchAction`), `LogbookViewModel`/`LogbookScreen` (`SavedStateHandle`, Tagesgruppierung, Filter `Alle`/`Unbestimmt`/`Altbestand`, Suche, `identifySpotting` für Unbestimmt & BR 423/430-Altbestand), `SpottingDetailViewModel`/`SpottingDetailScreen` (`SpottingDetailRoute(spottingId)`, `SavedStateHandle`-gesicherter Bearbeiten-/Kamera-Modus, `PhotoLightboxDialog`, Titelbild-Toggle, Löschen mit Titelbild-Warnung).
- **Einstieg für WP6c (Statistiken & Einstellungen):** `StatisticsScreen` und `SettingsRoute` sind in `TrainSammlerNavHost` bzw. `TopLevelDestination` verdrahtet und nutzen `spottingRepository`, `StatsCalculator`, `SpottingXpCalculator`, `bingoRepository` und `catalogRepository`.
- **Einstieg für WP8 (Karte, Offline & Accessibility):** `SpottingRecord` speichert bereits sanitisierte `latitude`/`longitude`/`stationOrLocationName` in Room; `SpottingLocationProviderContract` liefert optionale Vordergrund-Fixes ohne Play Services.

### Zentrale Domänen- & Datenschichten
- **`SpottingRepositoryContract` (`domain/spotting/`):** `observeAllSpottings()`, `observeTrainStates()`, `ensureSeeded()`, `saveSpotting(CreateSpottingRequest)`, `saveUnidentifiedSpotting(CreateUnidentifiedSpottingRequest)`, `identifySpotting(IdentifySpottingRequest)`, `updateSpotting(UpdateSpottingRequest)`, `deleteSpotting(spottingId)`, `setCustomCover(trainCatalogId, spottingId)`, `clearCustomCover(trainCatalogId)`, `reconcileOrphanPhotos(minTempAgeMs)`. Fehler als sealed `SpottingError`.
- **`SpottingXpCalculator` (`domain/spotting/`):** Einzige XP-Berechnungsquelle (`calculateRewardForCandidate`, `calculateSpottingPointsMap`) mit `GamificationRulesDto` und deterministischem Tiebreak `(spottedAtEpochMs asc, lowercase UUID asc)`.
- **`StatsCalculator` & `CollectionProgressCalculator` (`domain/stats/`):** 5 Ränge, Level-Formel, `rankProgress`, `pointsToNextRank`, alle 14 Achievements in `gamification.json`-Reihenfolge (inkl. `regio_commuter` ohne Doppelzählung, `auf_dem_land` ohne BR 605, `nahverkehrsexperte` dynamisch), `rarestSpot`, entkoppeltes `BingoStatsInput`, `percentageInt` maximal `99` solange unvollständig.
- **`TrainCatalogSearch` (`domain/search/`):** Tokenisierte `de_DE`-AND-Suche (NFD + Strip `\p{M}` + `ß`/`ẞ`→`ss`) über alle 11 iOS-Felder sowie `filterAndSort` (`SERIES`, `RARITY`, `NAME`, `UNSPOTTED_FIRST`).
- **`BingoGameEngine` (`domain/bingo/`):** Vollständiger Lebenszyklus (`loadOrCreateGame`, `startNewGame`, `toggleCell`, `replaceSingleCell`, `finishCurrentTrip`, `discardCurrentRound`, `updateTripTitle`) inkl. 8 bijektiver Icons + Joker `star.fill` (`BingoIconMapper`).
- **`PhotoFileStore` (`data/storage/`):** Reservierungsgeschütztes Vorab-Schreiben eindeutiger Dateinamen (`allocateUniquePhotoFileName`, `preparePhotoForTransaction`, `rollbackPreparedPhoto`), `stagePhoto` / `commitStagedPhoto` / `discardStagedPhoto`, `readPhoto` (`Found`/`Missing`/`Corrupted`), `reconcileOrphans` sowie WP7-Hooks `stageBatch` / `commitBatch` / `rollbackBatch`.
- **`BackupCompatibilityMapper` (`domain/backup/`):** v1/v2-JSON-Parsing, strikte `java.util.Base64`- und JPEG-Header-Prüfung, ISO-8601 (`OffsetDateTime`), GPS-Validierung, case-insensitive UUID-Deduplizierung, `customCovers` inkl. gültiger Legacy-Cover ohne Orphan-Legacy-Einträge.

---

## 9. Verifikation & bekannte Einschränkungen (WP6b)

- **Bestätigt (lokal, OpenJDK 17):** **207 Tests gesamt über 37 Suiten (183 ausgeführt, 24 opt-in `ScreenshotExportTest` übersprungen im Standardlauf, 0 Fehler)**, **`ScreenshotExportTest` separat 24/24 ausgeführt** (inkl. aller 11 WP6b-Screenshots: `quick_spot_sheet`, `spotting_with_photo`, `spotting_without_photo`, `spotting_unidentified`, `logbook_list`, `logbook_filter_unidentified`, `spotting_detail`, `spotting_edit`, `logbook_empty`, `logbook_dark`, `logbook_large_font`), `lintDebug` **0 Fehler / 27 reine Dependency-Versionshinweise (0 Projektcode-Warnungen)** (`GradleDependency`: 17, `NewerVersionAvailable`: 8, `AndroidGradlePluginVersion`: 2), `test_verify_apk.py` **10/10**, `verify_apk.py` bestanden (`app-debug.apk`: **47.587.646 Bytes**, `app-release-unsigned.apk`: **35.166.573 Bytes**, 112/112 SHA-256-identische `assets/shared/`-Dateien, nur erlaubte Berechtigungen).
- **Noch nicht umgesetzt:** Statistiken & Einstellungen (WP6c), DB-Bingo-UI/Share-Cards/SAF-Backup-Export/-Import (WP7), Karte (WP8) und Release-Signing (WP9).
- **Lokal nicht ausgeführt / Grenzen:** Instrumentierungslauf, physisches Android-Gerät (echte Kamera-App, echtes GPS, Photo Picker, TalkBack, Gesten, Scroll-Performance mit 1.000+ echten Fotos) sowie echte GitHub-Actions-Läufe für `feature/android-spotting-logbook`.

---

## 10. Nächste Arbeitspakete

- **WP6c:** Statistiken (XP, Ränge, Kategorie-Fortschritt, 14 Achievements) & Einstellungen.
- **WP7:** DB-Bingo-UI, Share-Cards & SAF-Backup v2/v1.
- **WP8:** Karte (MapLibre + OpenFreeMap nach Datenschutzprüfung), Offline & Barrierefreiheit.
- **WP9:** Google Play Internal Testing, Signing, `release-android.yml` & Geräteabnahme.
