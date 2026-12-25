# Android (`android/`)

> **Status: WP4 — Native Android Foundation umgesetzt (Branch `feature/android-foundation`).**  
> Baubares Grundgerüst mit 5 navigierbaren Hauptbereichen, TrainSammler-Designsystem, deterministischer `shared/`-Ressourcenpipeline, JVM-Unit-Tests, Lint und Android-CI. Fachfunktionen folgen in WP5 bis WP9.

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
| AGP / Kotlin | **8.13.2** / **2.2.21** | Verwaltet über `android/gradle/libs.versions.toml` |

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

# Gradle-Daemon nach Abschluss beenden (gibt RAM frei)
./gradlew --stop
```

### Konfiguration in `android/gradle.properties`

- `org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8`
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
    ├── build.gradle.kts      # App-Konfiguration & SyncSharedAssetsTask
    ├── proguard-rules.pro    # R8-Regeln für Release-Builds
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── kotlin/de/amon/trainsammler/
        │   │   ├── app/              # Application, MainActivity, AppContainer, TrainSammlerApp
        │   │   ├── navigation/       # Type-safe Routes, TopLevelDestination, NavHost
        │   │   ├── designsystem/     # Theme, Tokens, Typography, Icons & Komponenten
        │   │   ├── data/             # SharedAssetSource, SharedResourceLoader, Repository
        │   │   ├── domain/           # Enums & Katalogmodelle
        │   │   └── features/         # spotting, catalog, bingo, logbook, statistics, settings
        │   └── res/                  # Adaptive Icon, Themes (Light/Dark), Strings, Backup-Regeln
        └── test/                     # JVM-Unit-Tests (Loader, Exclusion, Tokens, Repository)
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

## 8. Bekannte Einschränkungen (WP4)

- Noch keine Room-Datenbank, keine Sichtungen, kein XP-/Achievement-Tracking, kein spielbares DB-Bingo, keine Kamera/Standort, keine Karte und kein Backup-v2-Export/-Import.
- Interaktive Geräteprüfung (Touch, Back-Gesten, TalkBack, Dark/Light-Wechsel, Schriftgrößen) ist offen, sofern kein physisches Android-Gerät per ADB angeschlossen ist.

---

## 9. Nächste Arbeitspakete

- **WP5:** Data & Domain Core (Room, `PhotoFileStore`, Seeder, XP, Stats, Token-AND-Suche, Bingo-Generator + Golden Fixtures G01–G12 & `bingo_invariants.json`).
- **WP6:** Core-UI (Train-Dex-Detail, Suche, Graustufen-Status, Schnell-Sichtung mit Kamera/Photo Picker/Standort, Logbuch-Liste, Stats).
- **WP7:** DB-Bingo, Share-Cards & SAF-Backup v2/v1.
- **WP8:** Karte (MapLibre + OpenFreeMap nach Datenschutzprüfung), Offline & Barrierefreiheit.
- **WP9:** Google Play Internal Testing, Signing, `release-android.yml` & Geräteabnahme.
