# Android – Plattformspezifische Hinweise (`android/AGENTS.md`)

Ergänzt die zentralen Regeln in [../AGENTS.md](../AGENTS.md) für alle Arbeiten unter `android/` und `scripts/android/`.

## Technische Leitplanken

- **Ziel:** Natives Android-Einzelmodulprojekt (`:app`), Kotlin `2.2.21`, Jetpack Compose, Material 3, Coroutines/Flow, Navigation Compose (Type-safe Routes), manuelle DI via `AppContainer`.
- **Unveränderbare Kennungen:** Application-ID `de.amon.trainsammler` (Debug: `de.amon.trainsammler.debug`). Nach dem ersten Google-Play-Upload dauerhaft unveränderbar.
- **Versionierung:** Gemeinsame fachliche Produktversion (`versionName`) und unabhängiger technischer `versionCode` werden zentral in `android/version.properties` gepflegt (Single Source of Truth für Gradle und `scripts/android/verify_apk.py`).
- **SDK-Konfiguration:** `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`.
- **Shared-Ressourcen (SSOT):** Produktdaten unter `shared/` dürfen niemals manuell nach `android/` kopiert werden. Die Gradle-Task `SyncSharedAssetsTask` (`android/app/build.gradle.kts`) bindet per Allowlist ausschließlich die 5 Produkt-JSONs (`trains.json`, `photos.json`, `incidents.json`, `gamification.json`, `tokens.json`) sowie `*.jpg` aus `shared/assets/trains/` in `assets/shared/` ein. Fixtures, Schemas, Dokumentation, Skripte und Secrets dürfen niemals im APK landen.
- **Design-Tokens & Farben:** 8-stellige Hex-Werte in `shared/design/tokens.json` liegen im Format `#RRGGBBAA` (nicht Android `#AARRGGBB`). Compose-Farben müssen immer über das `rgba`-Float-Array (`ColorValueDto.toComposeColor()`) erzeugt werden. Dynamic Color bleibt standardmäßig deaktiviert (`false`).
- **Persistenz (WP5/WP6a):** Room `2.7.2` mit KSP `2.2.21-2.0.5` und `exportSchema = true` (`TrainSammlerDatabase`, Version `1`, `android/app/schemas/` wird in Git versioniert und **ausschließlich** in `test`-Assets eingebunden — niemals in `main`-Assets). **Kein `fallbackToDestructiveMigration()`** verwenden. DataStore Preferences `1.1.7` mit getrennten Dateien: `bingo_preferences` (`selectedGridSize`, `difficultyMode`, `recentBoards`) und `train_dex_preferences` (`TrainDexViewMode`, Standard `GRID`). Keine zweite DataStore-Instanz auf dieselbe Datei anlegen.
- **Nutzerfotos (`PhotoFileStore`):** Speicherung ausschließlich als Dateien unter `filesDir/spotting_photos/<uuid>.jpg` (in Room nur der relative Dateiname). Strikte Dateinamen-Sanitierung, atomares Schreiben via `.tmp.<nonce>` + `fd.sync()` + `ATOMIC_MOVE`, Staging-API (`stagePhoto` / `commitStagedPhoto` / `discardStagedPhoto`, WP7-Batch-Hooks `stageBatch` / `commitBatch` / `rollbackBatch`); Dateien werden erst **nach** erfolgreichem DB-Commit ersetzt bzw. gelöscht.
- **Domänen-Single-Source & App-Start (WP5/WP6a):** Sämtliche Sichtungs-XP laufen über `SpottingXpCalculator` (ausschließlich gespeist aus `GamificationRulesDto`, keine fest codierten XP-Konstanten). UUID-Tiebreaks werden immer case-insensitiv in kanonischen Kleinbuchstaben (`UuidNormalizer`) durchgeführt. `AppContainer` verdrahtet `database`, `photoFileStore`, `catalogDataSeeder`, `spottingRepository`, `bingoPreferencesStore`, `trainDexPreferencesStore`, `bingoRepository`, `startupInitializer` und `createBingoGameEngine()` lazy/thread-safe ohne Main-Thread-DB-I/O. `TrainSammlerApplication.onCreate()` startet `startupInitializer.startAsync(applicationScope)` einmalig (`ensureSeeded()` → `reconcileOrphanPhotos(60_000L)`).
- **Offline, Datenschutz & Berechtigungen (WP6b):** Kein `coil-network-*`, kein Tracking/Firebase/AdMob, kein `INTERNET`, kein `READ_MEDIA_IMAGES`, kein `ACCESS_BACKGROUND_LOCATION` und keine `CAMERA`-Permission (System-Kamera via `ActivityResultContracts.TakePicture` + `FileProvider` unter `${applicationId}.fileprovider` / `cacheDir/camera_captures/`). Ausschließlich optionale Vordergrund-Standortberechtigungen (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`) werden kontextbezogen angefragt. Cloud Auto Backup bleibt über `android:allowBackup="false"`, `backup_rules.xml` und `data_extraction_rules.xml` ausgeschlossen; lokale direkte Geräteübertragung (`<device-transfer>`) ab Android 12 ist explizit geregelt.
- **Bildverarbeitung & Standort (WP6b):** `SpottingImageProcessor` (`inJustDecodeBounds` + Zweierpotenz-`inSampleSize`, `androidx.exifinterface.media.ExifInterface`, `Bitmap.scale`, max. 1.800 px / JPEG 80 % auf `Dispatchers.IO`, Originale unantastbar, `cleanupStaleCameraCaptures` schützt über `excludedPaths` aktive/wiederhergestellte Entwurfs- und Kamera-Temp-Dateien) und `SpottingLocationProvider` (`LocationManagerCompat.getCurrentLocation`, max. 180 s Alter, **ohne** automatisches System-`Geocoder`-Reverse-Geocoding in WP6b, da `android.location.Geocoder` Koordinaten über System-IPC an externe Netzwerkdienste senden kann; `placeName = null` + manuelle Bahnhofseingabe). Produktive Fotos laufen ausschließlich über `SpottingRepository` / `PhotoFileStore`.
- **Abhängigkeiten:** Minimal halten (kein Hilt/Dagger, kein Retrofit, kein `material-icons-extended`). Icons liegen schlank in `designsystem/icons/TrainSammlerIcons.kt`.
- **Signing:** Keine Keystores (`.jks`, `.keystore`), `keystore.properties` oder Play-Secrets ins Repository aufnehmen. Produktive Signierung erfolgt erst in WP9 über GitHub Secrets.
- **Compose Configuration Reads:** In Composables immer `LocalConfiguration.current` statt `LocalContext.current.resources.configuration` verwenden (`LocalContextConfigurationRead`).
- **UI-Screenshots (Opt-in):** `ScreenshotExportTest` läuft in Robolectric Native Graphics nur, wenn `-Dtrainsammler.exportScreenshotsDir=/pfad` gesetzt ist; im Standard-Testlauf und CI wird er regulär übersprungen.

## Lokale Prüfkommandos (8 GB RAM, kein Emulator)

Immer mit dem lokal vorhandenen OpenJDK 17 ausführen und nach Abschluss `./gradlew --stop` aufrufen, um RAM freizugeben. Keine parallelen Gradle- oder Xcode-Läufe starten.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
cd android

# Unit-Tests, Lint, Debug-APK & unsignierte Release-APK (sequenziell)
./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --stacktrace

# Daemon nach der Arbeit beenden
./gradlew --stop
```

## Shared- & APK-Checks (vor Änderungen an Katalog-/Datenverträgen bzw. Builds)

```bash
python3 scripts/shared/validate_shared.py
python3 scripts/shared/sync_assets.py --check
python3 scripts/shared/test_shared_tooling.py --require-shared
python3 scripts/android/test_verify_apk.py
python3 scripts/android/verify_apk.py
```
