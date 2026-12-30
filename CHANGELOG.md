# Changelog

Alle wesentlichen Änderungen an **TrainSammler** basieren auf der verifizierbaren Git-Historie. Plattformübergreifende Produktversionen werden künftig nach Plattform (`[iOS]`, `[Android]`, `[Shared]`, `[Repo/CI]`) getrennt aufgeführt.

## [Unreleased]

> **Hinweis:** Die folgenden WP6b-Änderungen befinden sich auf dem lokalen Feature-Branch `feature/android-spotting-logbook` (noch **nicht** auf `main` gemerged und nicht veröffentlicht). **WP6a** wurde via PR #5 (`df9d726`), **WP5** via PR #4 (`d82dea9`), **WP4** via PR #3 (`6aba376`) und Phase B (`shared/`) in `b70f76a` auf `main` gemerged.

### [Android]
- **WP6b Sichtungserfassung & Logbuch** (`android/`, Branch `feature/android-spotting-logbook`):
  - **Kamera, Galerie, Bildverarbeitung & Standort (`data/media/`, `data/location/`, Manifest):** System-Kamera via `ActivityResultContracts.TakePicture` + `FileProvider` (`cacheDir/camera_captures/`, keine `CAMERA`-Berechtigung), Android Photo Picker (`PickVisualMedia(ImageOnly)`, kein `READ_MEDIA_IMAGES`), `SpottingImageProcessor` (`inJustDecodeBounds` + Zweierpotenz-`inSampleSize`, `android.media.ExifInterface`, max. 1.800 px / JPEG 80 % auf `Dispatchers.IO`, Originale unverändert) und `SpottingLocationProvider` (`ACCESS_COARSE_LOCATION`/`ACCESS_FINE_LOCATION` nur kontextbezogen im Vordergrund, max. 180 s Alter, Satelliten-`GPS_PROVIDER` bevorzugt, bewusst **ohne** automatisches System-`Geocoder`-Reverse-Geocoding zur Vermeidung externer Koordinatenübertragungen; kein `INTERNET`, kein `ACCESS_BACKGROUND_LOCATION`). `scripts/android/verify_apk.py` & `test_verify_apk.py` (10/10) gezielt angepasst.
  - **Schnellsichtung & Formular (`features/spotting/`, Navigation):** Zentraler `+`-Button (BottomBar & NavigationRail) mit Kurztipp → `QuickSpotBottomSheet` (Reihenfolge: *Foto aufnehmen* signalrot, *Zug auswählen*, *Aus Galerie wählen*, *Später bestimmen* + Hinweis „Für die Kamera das Plus gedrückt halten.“) und Langdruck → direkter Kamerastart ohne Sheet (`HapticFeedbackType.LongPress`, TalkBack-Labels). `SpottingRoute(preselectedCatalogId, launchAction)` für Direkteinstieg aus `TrainDetailScreen`; `SpottingDetailRoute(spottingId)`; Chrome ausgeblendet auf Detail-/Spotting-/Settings-Routen. `SpottingViewModel` mit `SavedStateHandle`-Entwurf (ohne Bitmaps/ByteArrays), Double-Save-Schutz, `UnsavedChangesDialog`, Temp-Datei-Cleanup, XP-Vorschau via `SpottingXpCalculator`, kontextbezogenem GPS (niemals bei App-Start, Galerie-Import oder geändertem Datum) und One-Shot-Erfolgsfeedback. Wiederverwendbares `TrainPickerBottomSheet` (strikt ohne `legacy_s_bahn_423_430`).
  - **Logbuch & Sichtungsdetails (`features/logbook/`, `strings_logbook.xml`):** Chronologisches Logbuch im Fahrkartendesign (neueste zuerst, `Heute`/`Gestern`/Datum, Filter `Alle (N)` & `Unbestimmt (M)`, Suche inkl. „unbestimmt“/„offen“/„später“ und „altbestand“/„423“/„430“, stabile `LazyColumn`-Keys, klares Ersatz-Icon ohne falsches Katalogfoto). `Unbestimmt`- und `BR 423 / 430`-Altbestände direkt über `TrainPickerBottomSheet` + `identifySpotting(...)` auflösbar. `SpottingDetailScreen` mit `PhotoLightboxDialog`, Bearbeiten-Modus (Foto ersetzen/entfernen, Datum/Uhrzeit, Ort, Tz, Notizen, Zugzuordnung), Titelbild-Verwaltung (`setCustomCover`/`clearCustomCover`) und Lösch-Bestätigungsdialog mit expliziter Warnung bei aktiver Titelbild-Referenz.
  - **WP6b Senior Review Polish:** Schutz vor stillschweigendem Fotoverlust in `SpottingViewModel.save()` (Validierung/JPEG-Header-Prüfung auf `draftPhotoPath` vor dem Speichern bei vollständigem Entwurfserhalt); Cancellation- und Generation-Guards (`locationRequestGeneration`, `draftSessionGeneration`) gegen verspätete Standort- und Berechtigungsantworten nach manueller Bahnhofseingabe, Galerie-Import, Datumsänderung oder Abschluss; Deaktivierung des automatischen System-Reverse-Geocodings in WP6b; Wiederherstellung der strikten iOS-Parität für unbestimmte Sichtungen (Foto **oder** nicht leere Notiz, sowohl im Formular als auch beim Aufheben einer Zuordnung in `SpottingDetailViewModel`, inkl. direktem Lesen des synchronen `interactionState.value.editDraft`); Formulartitel „Neue Sichtung“, 48-dp-Touch-Target zum Foto-Entfernen und umbruchsichere Zeitangaben im Logbuch bei `fontScale = 1.6f`.
  - **Icons & Tests:** 10 weitere schlanke Vektor-Icons in `TrainSammlerIcons.kt`. **201 Tests gesamt über 37 Suiten (177 ausgeführt, 24 opt-in `ScreenshotExportTest` übersprungen im Standardlauf, 0 Fehler)**, **`ScreenshotExportTest` separat 24/24 ausgeführt** (inkl. aller 11 WP6b-Screenshots), `lintDebug` **0 Fehler / 59 Warnungen**, `assembleDebug` (`47.724.422 Bytes`) & `assembleRelease` (`35.175.029 Bytes`) grün, `verify_apk.py` & `test_verify_apk.py` (**10/10**) bestanden, `ios/`/`shared/`/`.github/` unverändert.
- **WP6a Designsystem, Navigation, Train-Dex & Zugdetailansicht** (`android/`, gemerged via PR #5 `df9d726`):
  - **WP5-Testkorrektur (separater Commit + CI-Hotfix):** Race Conditions in `SpottingAndBingoRepositoryTest.photoIntegrity_postCommitCancellationOnDispatcherSwitch_neverDeletesCommittedPhoto` über `CoroutineStart.LAZY` sowie gekapselten `TransactionExecutor` mit FIFO-Barriere, getrenntem `queryExecutor` und Timeout-/Hang-Schutz deterministisch behoben (kein Produktionsfehler in `SpottingRepository.kt`).
  - **Designsystem & Icons:** 18 weitere schlanke Vektor-Icons in `TrainSammlerIcons.kt`, `RailwayProgressTrack` (Doppelschiene + Schwellen + Knoten), `TrainPhotoImage` (`customCoverFile`-Fallback, `BiasAlignment`, Graustufen, `maxSizePx`), `RarityBadge`, `DiscoveryStatusBadge`, `TrainGridCard`, `TrainTicketListCard` (inkl. `HorizontalRailwayTicketShape`), `StateViews` und zentralisierte deutsche `strings.xml`. Alle Composables nutzen `LocalConfiguration.current` (0 `LocalContextConfigurationRead`-Fehler).
  - **Navigation & App-Start:** 4-Tab-Bottom-Bar (`Train-Dex`, `Logbuch`, `DB-Bingo`, `Statistik`) mit zentralem Signalrot-`+`-Button (`56×56 dp` → temporäre `SpottingRoute`), `NavigationRail` ab `600 dp`, Startpunkt `CatalogRoute`, ausgeblendete Chrome auf `TrainDetailRoute`/`SettingsRoute`. Einmalige asynchrone Startinitialisierung über `AppStartupInitializer` (`ensureSeeded()` → `reconcileOrphanPhotos(minTempAgeMs = 60_000L)`).
  - **Train-Dex (kombiniert A + B):** `CatalogViewModel` & `CatalogScreen` mit echten WP5-Daten (`catalogRepository`, `spottingRepository`, `TrainCatalogSearch`, `CollectionProgressCalculator`), 50 aktiven Baureihen (Legacy ausgeschlossen), unverfälschtem Kategorie-Fortschritt, erweiterbarer Suche, 4 Sortierungen, `Fehlt mir`-Toggle und persistiertem Ansichtswechsel (Raster als Standard / Fahrkartenliste) in eigenständiger DataStore-Datei `train_dex_preferences`. Adaptive Spaltenzahl (1 bei großer Schrift, 2 auf Smartphones, 3–4 auf größeren Screens) & Scroll-Anker-Erhalt beim Ansichtswechsel. `TrainCoverResolver` mit 3-Byte-JPEG-Header-Prüfung ohne Bitmap-Caching.
  - **Zugdetailansicht:** `TrainDetailViewModel` & `TrainDetailScreen` mit `HorizontalPager`-Galerie, Thumbnail-Streifen, konsolidiertem technischen Datenblatt (ohne redundante Status-Kachel), Spotter-Guide, Überblick, Einsatzgebiet, persönlichen Sichtungen (XP über `SpottingXpCalculator`, Tz-Deduplizierung über `TzNormalizer`), Titelbild-Umschaltung (`toggleCustomCover`), WP6b-Hook `onSpotTrain(catalogId)`, `PhotoLightboxDialog` und `PhotoAttributionSheet` (`http`/`https`-geprüftes `Intent.ACTION_VIEW` ohne `INTERNET`-Berechtigung).
  - **WP6a Senior Review Polish:** Abbau von `SpottingRoute` vor Tab-Wechseln (`navigateToTopLevel`) gegen gespeicherte Backstack-Fallen sowie Lifecycle-Guards (`RESUMED`) gegen Doppelklick-Navigation; automatisches Einscrollen der aktiven Kategorie inkl. Scroll-Fade-Indikatoren (`CategoryFilterRow`) und Scroll-Reset bei Filterwechsel; kompaktere `TrainTicketListCard` (`96×70 dp` Querformat-Vorschau + Kategorie/Vmax-Zeile ohne Leerraum); verbesserte visuelle Hierarchie in `TrainDetailScreen` (schlanke ungerahmte `ActivePhotoCaptionBar`, prominente `TitleHeaderSection`, konsolidierte Datenblatt-Karte, `maxSizePx`-Begrenzung auch für Nutzerfotos); erhöhter Dark-Mode-Kontrast für sekundäre Texte, `Fehlt`-Status und `Häufig`-Seltenheit; Korrektur des Kategorie-Fortschritts im Leerzustands-Screenshot (`Spezial: 6 von 6 entdeckt`) + 4 vollständige `TrainSammlerApp`-Shell-Screenshots; Behebung aller 11 Nicht-Versions-Lint-Warnungen (`ModifierParameter`, `UnusedResources`, `UseKtx`) sowie Abgleich der Paketaufteilung (`WP6b`: Sichtungserfassung & Logbuch, `WP6c`: Statistiken & Einstellungen).
  - **Tests & Verifikation (lokal, OpenJDK 17):** **154 Tests gesamt (141 ausgeführt, 13 opt-in `ScreenshotExportTest` übersprungen im Standardlauf, 0 Fehler)**, inkl. `TrainSammlerApplicationStartupTest` (realer Application-/MainActivity-Start) und `Application::class`-Isolation konkurrierender `AppContainer`-Tests; `ScreenshotExportTest` separat **13/13 ausgeführt** (Robolectric Native Graphics inkl. vollständiger App-Shell in Light & Dark), `lintDebug` **0 Fehler / 26 reine Versions-Hinweise (0 Projektcode-Warnungen)**, `test_verify_apk.py` **7/7**, `verify_apk.py` bestanden (112/112 SHA-256-identische `assets/shared/`-Dateien); Gradle-Daemon `MaxMetaspaceSize` auf `768m` angehoben.
  - **Shared-Checks:** `validate_shared.py`, `sync_assets.py --check` und `test_shared_tooling.py --require-shared` (36/36) bestanden; `ios/`, `shared/` und `.github/` unverändert.
- **WP5 Data & Domain Core** (`android/`, gemerged via PR #4 `d82dea9`):
  - **Persistenz & Speicher:** Room `2.7.2` + KSP `2.2.21-2.0.5` (`TrainSammlerDatabase`, Schema v1 mit `exportSchema = true` in `android/app/schemas/.../1.json`, **nur** in `test`-Assets eingebunden, kein `fallbackToDestructiveMigration`), DataStore Preferences `1.1.7` (`BingoPreferencesStore` + `InMemoryBingoPreferencesStore`), `CatalogDataSeeder` (idempotent ohne `custom_cover_spotting_id` oder Legacy-Waisen anzutasten), `PhotoFileStore` (atomares `.tmp.<nonce>` + `fd.sync()` + `ATOMIC_MOVE`, Staging- & WP7-Batch-Hooks, `PhotoReadResult`, Orphan-Cleanup), `SpottingRepository` und `BingoRepository`.
  - **ProGuard & `AppContainer`:** Room keep-Regeln in `proguard-rules.pro`; lazy/thread-safe Verdrahtung von `database`, `photoFileStore`, `catalogDataSeeder`, `spottingRepository`, `bingoPreferencesStore`, `bingoRepository` und `suspend createBingoGameEngine()` in `AppContainer.kt` unter Erhalt aller WP4-APIs.
  - **Domänenlogik (`domain/`):**
    - `model/`: `TrainCategory.isLocalTransit`, `PropulsionType.fullLabel` & `isAlternativeCleanPropulsion`, `SpotterFeature`, `LegacyTrainPlaceholder`, erweiterte `CatalogTrain`- und `CatalogSnapshot`-Felder (abwärtskompatibel).
    - `spotting/`: `TzNormalizer`, `UuidNormalizer` (case-insensitiver Kleinbuchstaben-Tiebreak gegen ASCII-Inversion), `SpottingXpCalculator` (einziger XP-Pfad aus `GamificationRulesDto`), `SpottingError`, `SpottingRepositoryContract`.
    - `stats/`: `StatsCalculator` (5 Ränge, Level-Formel, alle 14 Achievements inkl. `regio_commuter`-Altbestand ohne Doppelzählung, `auf_dem_land` ohne BR 605, `nahverkehrsexperte` dynamisch, `rarestSpot`-Tiebreak, entkoppeltes `BingoStatsInput`) und `CollectionProgressCalculator` (`percentageInt` max. 99 % solange unvollständig).
    - `search/`: `TrainCatalogSearch` (NFD + Strip `\p{M}` + `Locale.GERMAN` + `ß`/`ẞ`→`ss` tokenisierte AND-Suche über alle 11 iOS-Felder, Sortierung nach `SERIES`, `RARITY`, `NAME`, `UNSPOTTED_FIRST`, gemeinsamer natürlicher Baureihen-Comparator).
    - `bingo/`: `BingoModels`, `BingoIconMapper` (bijektive 8-Icon-Map + Joker `star.fill`), `BingoBoardGenerator` (`ICE_IC_ONLY`, Quoten & History aus `GamificationRulesDto`, `exclusivityGroup`, garantierte leichte Linie), `BingoGameEvaluator`, `BingoGameEngine` und `BingoRepositoryContract`/`BingoPreferencesContract` (Standard-Raster `3×3`).
    - `backup/`: `BackupCompatibilityMapper` & DTOs als WP5-Fundament für G12 (v1/v2-Parsing, strikte `java.util.Base64`- und JPEG-Header-Prüfung, ISO-8601 via `OffsetDateTime`, GPS-Grenzen, case-insensitive UUID-Deduplizierung, `customCovers` inkl. gültiger Legacy-Cover ohne Orphan-Legacy; noch ohne SAF-UI/Export).
  - **WP5 Senior Review Polish:** Reservierungsgeschütztes Vorab-Schreiben eindeutiger Foto-Dateinamen (`allocateUniquePhotoFileName`, `preparePhotoForTransaction`, `rollbackPreparedPhoto`) vor `database.withTransaction`, commitsicherer Transaktions-Wrapper (`executeCommitSafePhotoTransaction` mit `ensureActive()`, `withContext(NonCancellable)` und `enteredCommitPhase`-Guard gegen Foto-Löschung nach erfolgtem oder unbekanntem SQLite-Commit) + `Mutex`-koordiniertes `reconcileOrphanPhotos` gegen Cancellation-/Crash-Dangling-References und TOCTOU-Races; JPEG-Header-Prüfung beim Schreiben/Backup-Mapping; GPS-Sanitisierung im `SpottingRepository`; kanonisches DataStore-Singleton-Caching pro Zieldatei und Standard-Rastergröße `3` in `DataStoreBingoPreferencesStore`; geänderte-Zeilen-Prüfung in `TrainDao.updateCatalogFields` sowie Index-Nutzung in `BingoDao.deleteCellsForGame` und `SpottingDao`; iOS-Parität bei gültigen `legacy_s_bahn_423_430`-Custom-Covern und `ß`-Such-Folding.
  - **Tests & Verifikation (lokal, OpenJDK 17):** **108/108 Tests grün** (WP4: 18, `data`/Robolectric SDK 34: 26, `domain`: 29, `bingo`: 22 inkl. 6 × 1.000 generierter Bretter & Feldtausche, `golden`: 12 für **G01–G12** [G12 als WP5-Fundament], `integration`: 1), `:app:compileDebugAndroidTestKotlin` erfolgreich (`TrainSammlerDatabaseInstrumentedTest.kt` kompiliert, lokal nicht ausgeführt), Android Lint **0 Fehler / 26 reine Versions-Hinweise**, `test_verify_apk.py` **7/7**, `verify_apk.py` bestanden (`app-debug.apk`: 46.402.893 Bytes, `app-release-unsigned.apk`: 34.246.333 Bytes, jeweils exakt 112 `assets/shared/`-Dateien, 0 Schemas/Fixtures/Docs/Secrets).
  - **Shared-Checks:** `validate_shared.py`, `sync_assets.py --check` und `test_shared_tooling.py --require-shared` (36/36) bestanden; `ios/` und `shared/` unverändert.
  - **Dokumentation:** `android/AGENTS.md`, `android/README.md` (inkl. WP6-Schnittstellen), `AGENTS.md`, `README.md`, `docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md` und `docs/testing/README.md` aktualisiert.
- **WP4 Native Android Foundation** (`android/`, gemerged via PR #3 `6aba376`):
  - Gradle-Kotlin-DSL-Einzelmodulprojekt (`:app`) mit offiziellem Gradle Wrapper (`8.13`, SHA-256 verifiziert), Version Catalog (`gradle/libs.versions.toml`), AGP `8.13.2`, Kotlin `2.2.21`, `compileSdk 36`, `targetSdk 36`, `minSdk 26`, Version `2.1.0` (`versionCode = 1`), `de.amon.trainsammler` (Debug: `.debug`).
  - Ressourcenschonende `gradle.properties`-Konfiguration für 8-GB-RAM-Systeme (`-Xmx1536m`, `workers.max=2`, `parallel=false`, `kotlin.compiler.execution.strategy=in-process`).
  - Deterministische Allowlist-Einbindung aus `shared/` über die cachebare Gradle-Task `SyncSharedAssetsTask` (exakt 5 Produkt-JSONs + 107 Katalog-JPEGs in `assets/shared/`; Fixtures, Schemas, Dokumentation, Skripte und Secrets strikt ausgeschlossen).
  - Strikter `SharedResourceLoader`, `SharedAssetSource` und `SharedCatalogRepository` inkl. Validierungs-Parität zu iOS (Legacy-ID-, Legacy-Asset-, Lizenz-, `focalPoint`- und Regel-Checks).
  - TrainSammler Material-3-Designsystem aus `shared/design/tokens.json` (RGBA-Parsing gegen `#RRGGBBAA`-Fallen, Dynamic Color deaktiviert, Monospace-Typografie, `RailwayProgressTrack`, `RailwayTicketCard`, `TrainPhotoImage` mit exaktem `BiasAlignment`-Fokuspunkt, `TrainCatalogCard` mit legendärem Goldrahmen, `RarityBadge`, schlanke Vektor-Icons ohne `material-icons-extended`).
  - Adaptive Navigation für die 5 Hauptbereiche (**Spotten**, **Train-Dex**, **DB-Bingo**, **Logbuch**, **Statistiken**) sowie **Einstellungen** (`NavigationBar` < 600 dp, `NavigationRail` >= 600 dp, Edge-to-Edge, Light/Dark, `fontScale >= 1.5f` Einspalten-Raster im Train-Dex).
  - Adaptives Android-App-Icon aus dem bestehenden iOS-Artwork (iOS-Datei unverändert).
  - Datenschutz- & Backup-Regeln: keine Laufzeitberechtigungen im Manifest; Cloud Auto Backup über `android:allowBackup="false"`, `backup_rules.xml` und `data_extraction_rules.xml` ausgeschlossen; lokale direkte Geräteübertragung (`<device-transfer>`) ab Android 12 erlaubt.
  - JVM-Unit-Tests (`SharedResourceLoaderTest`, `GeneratedAssetsExclusionTest`, `DesignTokensParsingTest`, `SharedCatalogRepositoryTest`, `CatalogViewModelTest`, `TopLevelDestinationTest`).
  - WP4 Senior Review Polish: `android/version.properties` als zentrale Versionsquelle, dynamischer `SharedAssetsTestArgsProvider`, R8-sichere `TopLevelDestination.routeClass`-Prüfung (`hasRoute(KClass)`) plus ProGuard-Keep-Regel, einheitlicher `TrainSammlerNavHost` über den 600-dp-Breakpoint, asynchrones `AppContainer`-Laden (`tokens.json` synchron, Rest auf `Dispatchers.IO`), natürliche `seriesCode`-Sortierung, `SavedStateHandle`-Wiederherstellung im `CatalogViewModel`, `RarityBadge(onPhoto = true)`-Kontrast, erweiterte `SharedResourceLoader`-Validierungsparität zu iOS sowie Behebung aller 4 Nicht-Dependency-Lint-Warnungen (`tools:targetApi="33"`, `mipmap-anydpi/`, monochromes Adaptive Icon).
  - Dokumentation: `android/AGENTS.md` angelegt und `android/README.md`, `AGENTS.md`, `README.md`, `docs/architecture/*` und `docs/testing/README.md` aktualisiert.

### [CI/Tooling]
- `.github/workflows/ci-android.yml` hinzugefügt und im WP4-Review gehärtet: pfadgefilterter Ubuntu-Workflow (JDK 17, Gradle Caching ohne ungültiges `build-root-directory`, explizite Android-SDK-Prüfung, `validate_shared.py`, `sync_assets.py --check`, Gradle Wrapper Validation, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug :app:assembleRelease`, dynamische APK-Prüfung via `scripts/android/test_verify_apk.py` & `scripts/android/verify_apk.py` ohne SIGPIPE-Pipeline oder fest einprogrammierte Asset-/Versionswerte) mit stabilem Gate-Job **`Android CI Gate`**; reine iOS-Änderungen lösen keinen Android-Build aus.

### [Shared]
- Single Source of Truth unter `shared/` aufgebaut (Phase B, WP2/WP3 auf `feature/shared-catalog`):
  - `shared/catalog/trains.json`: 50 aktive Baureihen, `legacyPlaceholder` (`legacy_s_bahn_423_430`) und 33 `legacySeriesCodeToCatalogID`-Mappings mit plattformneutralen `iconKey`s.
  - `shared/catalog/photos.json` & `shared/assets/trains/*.jpg`: 107 byte-identische JPEGs (inkl. Legacy-Asset `et_423.jpg`), 34 `focalPoint`-Overrides, 11 zugelassene Lizenzen und SHA-256-Prüfsummen.
  - `shared/bingo/incidents.json`: 240 DB-Bingo-Ereignisse (`ICE_IC_ONLY`, 21 `exclusivityGroup`s) mit `iconKey` und `legacySfSymbol`.
  - `shared/rules/gamification.json`: XP-Regeln, 5 Ränge, Bingo-Quoten/Bonus und 14 Achievement-Definitionen.
  - `shared/design/tokens.json`: Adaptive Light/Dark-Farben, Solide Farben, Gradients, Bingo-Seltenheitsfarben, Spacing, Radius, Shadow und Motion-Tokens.
  - `shared/schemas/`: JSON Schema Draft 2020-12 für `train`, `photo`, `bingo`, `gamification`, `tokens` (inkl. `x-sf-symbol-map`: 75 Spotter-, 8 Bingo-, 17 Gamification-Icons) sowie `backup-v2.schema.json`.
  - `shared/AGENTS.md` und `shared/README.md` mit Verbindlichkeitsregeln, 7 Standard-Workflows und kanonischen `iconKey`-Tabellen.

### [iOS]
- `ios/Models/SharedResourceLoader.swift` eingeführt (DTO-Loader für `TrainCatalog`, `PhotoCatalog`, `GamificationRules`, `DesignTokens` sowie `SharedIconResolver` und `SharedColorResolver`).
- Katalogdaten (`TrainCatalogMetadata.swift`), Bild-Fokuspunkte (`TrainImageView.swift`), DB-Bingo (`BingoItem.swift`, `BingoGame.swift`, `BingoViewModel.swift`), Gamification/Stats (`StatsViewModel.swift`, `Enums.swift`, `SpottedTrain.swift`, `TrainModel+Identification.swift`), Design-Tokens (`AppTheme.swift`) und `DataSeeder.swift` (inkl. Guard gegen leeren Katalog und Legacy-ID in `trains[]`) auf die aus `shared/` synchronisierten Datasets umgestellt.
- `scripts/ios/generate_project.py` und `ios/trainSammler.xcodeproj/project.pbxproj` um `SharedResourceLoader.swift` ergänzt; `scripts/ios/bingo-check/main.swift` angepasst.
- Deterministisch synchronisierte Assets (225 verwaltete Dateien: 5 Datasets, 107 `.imageset`s, `ATTRIBUTION.md`) sowie `ios/SharedSyncManifest.json` übernommen.

### [CI/Tooling]
- Reine Python-3-Standardbibliothek-Skripte (ohne externe Abhängigkeiten) unter `scripts/shared/` ergänzt:
  - `scripts/shared/validate_shared.py`: Validiert JSON-Schemas (Draft 2020-12-Subset), ID-Eindeutigkeit, Referenzen, JPEG-Header/-Größe, SHA-256, Lizenz-Allowlist & NC/ND-Ausschluss, `focalPoint`-Grenzen, `iconKey`-Mappings, Bingo-Quoten sowie Fixtures.
  - `scripts/shared/sync_assets.py`: Synchronisiert deterministisch nach `ios/Assets.xcassets/`, generiert `ATTRIBUTION.md` (inkl. Header-Hinweis) und pflegt `ios/SharedSyncManifest.json`; bietet `--check` für Read-only-Drift-Checks und bereinigt verwaiste Dateien.
  - `scripts/shared/test_shared_tooling.py`: 36 Unit- und isolierte Negativ-/Integrationstests (inkl. `--require-shared`).
- `.github/workflows/ci-shared.yml` mit Pfadfilter und Gate-Job **`Shared CI Gate`** hinzugefügt; `.github/workflows/ci-ios.yml` um `validate_shared.py`, `sync_assets.py --check` und Ausschlussprüfung für `fixtures`/`schemas` im Release-Bundle erweitert.
- **Review-Härtung (Phase B):**
  - `validate_shared.py` erzwingt `shared/schemas/backup-v2.schema.json`, `shared/fixtures/` (alle 5 Unterordner, alle 17 kanonischen Dateien G01–G12 & `bingo_invariants.json`), `backup-v2.schema.json`-Konformität aller drei v2-Backups, strikte Base64-Unterscheidung zwischen gültigen Backups und dem bewussten Rollback-Fixture (`g12_corrupt_base64_rollback.json`) sowie das Verbot von `isLegacyAsset`-Fotos in aktiven Zügen.
  - `SharedResourceLoader.swift` legt direkte `public static func decode*(from:)`-Methoden für alle 4 Datasets offen, entfernt die duplizierten produktiven Fallback-Regeln für `GamificationRules`/`DesignTokens` (nur minimaler leerer `#if DEBUG`-Preview-Platzhalter unter `XCODE_RUNNING_FOR_PREVIEWS=1`) und prüft über `validateAllResources()` sämtliche 5 Datasets inkl. `BingoCatalog` vor Datenbank-Schreibzugriffen; `scripts/ios/bingo-check/main.swift` lädt `gamification.json` direkt über `BingoCatalog.configureRules(from:)`.
  - `GoldenFixturesTests.swift` prüft die tatsächlichen produktiven Decoder und Validatoren direkt gegen Negativfälle.

### [Tests]
- Plattformübergreifende Golden Test Fixtures unter `shared/fixtures/` angelegt: **G01–G12** (XP, Tz-Normalisierung, case-insensitiver UUID-Tiebreak, unbestimmte Sichtungen, verzögerte Zuordnung, Unassign, v2.0-Waise, 2× `BR 423 / 430`-Klärung, `BR 605`-DMU-Ausschluss, Achievements/Ränge, `de_DE`-Token-AND-Suche, Backup-v2/v1-Roundtrip & Rollback) sowie `shared/fixtures/bingo/bingo_invariants.json`.

### [Repo/CI]
- Monorepo-Migration Phase A (`refactor/monorepo`, gemerged nach `main` via PR #1 `e866c55`): Bestehendes iOS-Projekt per `git mv` nach `ios/` verschoben.
- Aktive iOS-Skripte nach `scripts/ios/` verschoben und arbeitsverzeichnisunabhängig gemacht; vier historische v1.x-Skripte nach `scripts/archive/` ausgelagert.
- Platzhalter-Dokumentation für geplante Bereiche `android/` und `shared/` sowie zentrale Dokumentation unter `docs/` und `AGENTS.md` angelegt.
- `.github/workflows/testflight.yml` durch pfadgefiltertes `.github/workflows/ci-ios.yml` (mit stabilem Gate-Job `iOS CI Gate`) und explizites `.github/workflows/release-ios.yml` (Trigger: `ios-v*` oder `workflow_dispatch`) ersetzt.
- Review-Härtung (WP0/WP1): `ci-ios.yml` prüft Umbenennungen/Löschungen (`--no-renames`, `core.quotePath=false`) SIGPIPE-frei per Here-String, wertet `run_ios` im Gate strikt aus und vermeidet `SIGPIPE`-Fehlalarme bei der DEBUG-Symbolprüfung; `release-ios.yml` prüft in einem Ubuntu-Preflight-Job (mit gequoteten Python-Heredocs) standardmäßig `HEAD == origin/main`, einen grünen `ci-ios.yml`-Lauf mit tatsächlich ausgeführtem erfolgreichem Job `iOS Build, Tests & Release Check` (übersprungener Build genügt nicht) und frühere erfolgreiche Releases desselben Commits (mit expliziten `workflow_dispatch`-Opt-ins `allow_rerelease` / `allow_older_main_commit`) und bereinigt zusätzlich `ci_keychain`.
- Relativen Link in `ATTRIBUTION.md` auf `ios/Models/TrainCatalogMetadata.swift` korrigiert sowie drei vorbestehende Swift-6-Sendability-Warnungen in `ios/trainSammlerTests/LocationManagerTests.swift` per Actor-Wrapper behoben.
- `.gitignore` für Monorepo, Android/Gradle, Signing-Artefakte und `generated_images/` erweitert.
- Keine funktionalen Änderungen an der iOS-App, keine Datenextraktion (Phase B) und noch keine Android-Implementierung.

---

## [2.1] – 2026-12-25 (iOS)

### Hinzugefügt
- Erweiterung des Train-Dex von 34 auf **50 aktive Katalogeinträge** (19 Fernverkehr, 18 Regionalverkehr, 7 S-Bahn, 6 Sonder- & Testzüge) inkl. 33 neuer verifizierter Wikimedia-Commons-Fotos.
- Eigene **S-Bahn**-Kategorie und Trennung der bisherigen `BR 423 / 430` mit sicherer Altbestand-Klärung (`legacy_s_bahn_423_430`).
- **Persönliche Titelbilder** aus eigenen Sichtungsfotos im Train-Dex.
- **Unbestimmte Sichtungen** („Erst fotografieren, später bestimmen“ mit 0 XP bis zur Zuordnung; verwaiste v2.0-Alteinträge behalten 50 XP).
- **6 zusätzliche Achievements** (insgesamt **14 Achievements**).
- Erweiterte Katalogsuche über Regionen, Betreiber, Antriebsart, Hersteller und Schlagwörter.
- Stabile `catalogID`s, zentralisierte Katalogmetadaten, `SpottingService` und SwiftData-Lightweight-Migration.
- **Backup-Schema v2** mit v1-Import, persönlichen Titelbildern und atomarem Rollback.
- Neues XCTest-Target (`trainSammlerTests`) inkl. Migrations-, Backup-, Standort-, Cover-, Stats- und Such-Tests.

### Geändert & Behoben
- App-übergreifendes Designsystem (adaptive WCAG-AA-Farben in Light/Dark, fotografische Sammelkarten, Graustufen für unentdeckte Züge, Ticket-Design, streckenförmige Fortschrittsanzeige, überarbeitete Schnell-Sichtung und ruhigeres DB-Bingo).
- Korrektur des Alstom Coradia iLint auf **BR 554** und Überarbeitung von Bildzuordnungen.
- Review-Polish (`511184f`): Härtung der Standort-Aktualität (`freshLocation` / `freshPlaceName`, Schutz vor veralteten Bahnhof-A-Daten), Schutz vor verwaistem Legacy-Eintrag bei Backup-Covern, Behandlung leerer `photoBase64`-Strings, vollständige Thumbnail-Cache-Invalidierung, Unassign-Status in `updateSpotting`, Bereinigung leerer Legacy-Modelle in `deleteAllSpottings` sowie exakteres v2.0-Migrationsfixture.

---

## [2.0] – 2026-12-08 (iOS)

- Aktualisiertes AppIcon (Build 2).
- Überarbeitetes UI-Designsystem, Offline-`BingoCatalog` (`incidents.json`) und Produktionshärtung.
- Versionssprung auf 2.0 für TestFlight-Release.

## [1.9] – 2026-11-24 (iOS)

- DB-Bingo mit optionaler Speicherung im Logbuch, Kamera & Bildkomprimierung, editierbares Logbuch, Achievements, Share-Cards und lokales JSON-Backup (v1).

## [1.8] – 2026-11-13 (iOS)

- Umstellung des CI-Runners auf `macos-26` (Xcode 26+) und Fastlane-Automatisierung für TestFlight inkl. automatischer Buildnummernvergabe.

## [1.7] – 2026-11-02 / 2026-11-13 (iOS)

- Neuausbalancierung des DB-Bingo-Katalogs und der Brett-Seltenheitsverteilung.
- Konfiguration als iPhone-only App, minimalistische DB-Bingo-UI, DACH-Train-Dex-Erweiterung und Asset-Audit.

## [1.6] – 2026-10-14 (iOS)

- Integration von DB-Bingo ins Logbuch, erweiterter Vorfall-Katalog, Foto-Lightbox und `BingoHistorySheet`.

## [1.1] – 2026-09-29 (iOS)

- Dynamische `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` in `Info.plist`, mehrteilige Vollfarb-Fotogalerie, Spotter-Guide und Direkt-Erfassung.
