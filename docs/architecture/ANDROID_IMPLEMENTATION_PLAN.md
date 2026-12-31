# Android-Implementierungsplan (`docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md`)

> **Status:** **WP4 (`6aba376`, PR #3), WP5 (`d82dea9`, PR #4) & WP6a (`df9d726`, PR #5) auf `main` gemerged. WP6b (Sichtungserfassung & Logbuch) auf Branch `feature/android-spotting-logbook` umgesetzt und im unabhängigen Android Senior Review (`06`) für die Integration abgenommen** (`QuickSpotBottomSheet`, `+`-Langdruck, System-Kamera/`FileProvider`, Photo Picker, optionaler lokaler Vordergrund-Standort ohne automatisches Reverse Geocoding, `SpottingViewModel`/`SpottingScreen`, Logbuch mit `Alle`/`Unbestimmt`/`Altbestand`, Nachbestimmung/Altbestand, Prozess-Tod-gesicherter `SpottingDetailScreen`, 183/183 ausgeführte Standardtests + 24/24 opt-in Screenshot-Exporte, 0 Projektcode-Lint-Warnungen; physische Geräteabnahme steht vor Release noch aus). WP6c–WP9 folgen.

---

## 1. Verbindliche Plattformziele

| Einstellung | Vorgabe |
| --- | --- |
| Application-ID (Release) | `de.amon.trainsammler` (nach erstem Google-Play-Upload dauerhaft unveränderbar) |
| Application-ID (Debug) | `de.amon.trainsammler.debug` |
| Geplante Startversion | **`2.1.0`** (gemeinsame fachliche Produktversion mit iOS; unabhängiger technischer `versionCode`) |
| `minSdk` / `targetSdk` / `compileSdk` | `26` (Android 8.0) / `36` (Android 16, Google-Play-Pflicht seit 31.08.2026) / `36` |
| Architektur | Einzelmodul `:app`, Kotlin, Jetpack Compose, Material 3, Room, Coroutines/Flow, manuelle `AppContainer`-DI |
| Build-System | Gradle Kotlin DSL + `gradle/libs.versions.toml` |

---

## 2. Vorgesehener Technologie-Stack

- **UI:** Jetpack Compose BOM, Material 3, schlankes Vektor-Icon-Set (statt schwerer `material-icons-extended`).
- **Navigation:** Navigation Compose (Type-safe Routes, Predictive Back).
- **Persistenz:** Room + KSP (`exportSchema = true`) + DataStore Preferences (`gridSize`, `difficultyMode`, `recentBoards`).
- **Serialisierung:** `kotlinx.serialization-json` (mit Streaming für große Backups).
- **Bilder:** Coil 3 + AndroidX `ExifInterface` + Downsampling (max. 1.800 px / JPEG 80 %).
- **Karte (bevorzugt, vorbehaltlich Datenschutzprüfung):** **MapLibre Native Android + `maplibre-compose` + OpenFreeMap** (kostenfrei, kein API-Key, kein Billing-Konto, optional PMTiles-offlinefähig; App-spezifischer `User-Agent` und sichtbare OSM-Attribution). Alternative Bewertung vor WP8/WP9 dokumentieren.
- **Tests:** JUnit, `kotlinx-coroutines-test`, Turbine, Robolectric, Room-Tests, Compose UI-Tests.
- **Bewusst vermieden:** Kein Hilt/Dagger, kein Retrofit/Backend-Layer, kein CameraX (System-Kamera-Intent reicht), kein Firebase/Analytics/Crashlytics/AdMob, kein WorkManager.

---

## 3. Daten- & Dateispeicherkonzept

- **Room-Tabellen:** `trains` (PK = `catalogID`), `spottings` (PK = UUID, FK → `trains.id`), `bingo_games`, `bingo_cells`.
- **Nutzerfotos als Dateien:** Speicherung in `filesDir/spotting_photos/<uuid>.jpg`, in Room liegt **nur** der relative Dateiname (`photoFileName`). Vermeidet SQLite-`CursorWindow`-Limits (~2 MB) und senkt den RAM-Verbrauch.
- **Backup v2/v1:** Storage Access Framework (`CreateDocument` / `OpenDocument`), Streaming-Base64-Export/-Import, transaktionales `withTransaction { … }` inkl. Aufräumen temporärer Dateien bei Fehler. Beim Export werden die 8 bekannten SF-Symbol-Namen für `bingoGames[].cells[].iconName` geschrieben (Kompatibilität mit iOS 2.1).

---

## 4. Datenschutz, Auto-Backup & Berechtigungen

- **Cloud Auto Backup ausgeschlossen:** `android:allowBackup="false"`, `android:fullBackupContent="@xml/backup_rules"` (API 26–30) und `android:dataExtractionRules="@xml/data_extraction_rules"` (API 31+) mit explizitem `<exclude>` unter `<cloud-backup>`.
- **Lokale direkte Geräteübertragung:** `<device-transfer>` darf unterstützt werden (über `dataExtractionRules.xml` explizit geregelt und in `PRIVACY.md` transparent erklärt).
- **Berechtigungen:**
  - Standort (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`) nur im Vordergrund bei Bedarf; in WP6b bewusst **ohne** automatisches System-`Geocoder`-Reverse-Geocoding (keine externe Koordinatenübertragung ohne ausdrückliche Datenschutzprüfung/-freigabe; Bahnhof/Ort manuell).
  - System-Kamera ohne `CAMERA`-Manifest-Permission über `ActivityResultContracts.TakePicture` + `FileProvider` (`cacheDir/camera_captures/`) sowie `<uses-feature android:name="android.hardware.camera" android:required="false" />`.
  - **Keine** `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` dank Jetpack **Photo Picker (`PickVisualMedia`)**.
- **Google Play Data Safety:** Vor Veröffentlichung prüfen (insb. OpenFreeMap-Kartenabruf, System-`Geocoder`, keine Tracking-/Werbe-SDKs).

---

## 5. Ressourcenschonende Entwicklung (8 GB RAM)

- **Headless CLI-Setup** (erst zu Beginn von WP4 installieren): JDK (`temurin@17`) + Android Command-Line Tools (`platform-tools`, `platforms;android-36`, `build-tools;36.0.0`) — **ohne** lokalen Emulator und Android-Studio-Dauerbetrieb.
- **Physisches Android-Testgerät** per USB/WLAN-ADB.
- **`android/gradle.properties`-Limits:** `-Xmx1536m`, `org.gradle.workers.max=2`, `org.gradle.parallel=false`, `kotlin.compiler.execution.strategy=in-process`. Nach lokaler Arbeit `./gradlew --stop`.
- **CI:** Vollständige Builds, Lint & JVM-Tests in GitHub Actions (`ubuntu-latest`).

---

## 6. Arbeitspakete (Übersicht)

| WP | Paket | Ziel | Abhängig von |
| --- | --- | --- | --- |
| WP4 | Android-Foundation | Gradle KDSL, Theme, Navigation, DI, `shared/`-Pipeline, `ci-android.yml` | WP1 (+ WP2) — **gemerged (`6aba376`, PR #3)** |
| WP5 | Data & Domain Core | Room `2.7.2`/KSP `2.2.21-2.0.5`, DataStore `1.1.7`, `PhotoFileStore`, Seeder, XP, Stats, Suche, Bingo, G01–G12 (G12-Fundament) | WP3, WP4 — **gemerged (`d82dea9`, PR #4)** |
| WP6a | Designsystem, Navigation, Train-Dex & Detail | Theme/Ticket-Komponenten, 4-Tab + `+`-Navigation, A+B Train-Dex, Zugdetail mit Galerie & Bildnachweis, `AppStartupInitializer` | WP5 — **gemerged (`df9d726`, PR #5)** |
| WP6b | Sichtungserfassung & Logbuch | Kamera, Photo Picker, Standort, manuelle Ortsangabe, Tz, „später bestimmen“, Logbuch-Liste, Nachbestimmung & BR 423/430-Altbestand | WP6a — **umgesetzt & für Integration abgenommen auf `feature/android-spotting-logbook`** |
| WP6c | Statistiken & Einstellungen | XP, Ränge, Kategorie-Fortschritt, 14 Achievements & App-Einstellungen | WP6a, WP6b |
| WP7 | DB-Bingo, Share-Cards & Backup | 3×3/4×4/5×5, Feldtausch, Archiv, PNG-Share-Cards, SAF-Backup v2/v1 | WP5 |
| WP8 | Karte, Offline & Accessibility | MapLibre + OpenFreeMap (nach Datenschutzprüfung), TalkBack, Font Scale | WP6 |
| WP9 | Play Internal Testing | Keystore/Secrets, `release-android.yml`, Data Safety, `PRIVACY.md`, Geräteabnahme | WP7, WP8 |
