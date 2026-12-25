# Android – Plattformspezifische Hinweise (`android/AGENTS.md`)

Ergänzt die zentralen Regeln in [../AGENTS.md](../AGENTS.md) für alle Arbeiten unter `android/` und `scripts/android/`.

## Technische Leitplanken

- **Ziel:** Natives Android-Einzelmodulprojekt (`:app`), Kotlin `2.2.21`, Jetpack Compose, Material 3, Coroutines/Flow, Navigation Compose (Type-safe Routes), manuelle DI via `AppContainer`.
- **Unveränderbare Kennungen:** Application-ID `de.amon.trainsammler` (Debug: `de.amon.trainsammler.debug`). Nach dem ersten Google-Play-Upload dauerhaft unveränderbar.
- **Versionierung:** Gemeinsame fachliche Produktversion (`versionName`) und unabhängiger technischer `versionCode` werden zentral in `android/version.properties` gepflegt (Single Source of Truth für Gradle und `scripts/android/verify_apk.py`).
- **SDK-Konfiguration:** `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`.
- **Shared-Ressourcen (SSOT):** Produktdaten unter `shared/` dürfen niemals manuell nach `android/` kopiert werden. Die Gradle-Task `SyncSharedAssetsTask` (`android/app/build.gradle.kts`) bindet per Allowlist ausschließlich die 5 Produkt-JSONs (`trains.json`, `photos.json`, `incidents.json`, `gamification.json`, `tokens.json`) sowie `*.jpg` aus `shared/assets/trains/` in `assets/shared/` ein. Fixtures, Schemas, Dokumentation, Skripte und Secrets dürfen niemals im APK landen.
- **Design-Tokens & Farben:** 8-stellige Hex-Werte in `shared/design/tokens.json` liegen im Format `#RRGGBBAA` (nicht Android `#AARRGGBB`). Compose-Farben müssen immer über das `rgba`-Float-Array (`ColorValueDto.toComposeColor()`) erzeugt werden. Dynamic Color bleibt standardmäßig deaktiviert (`false`).
- **Offline & Datenschutz:** Kein `coil-network-*`, kein Tracking/Firebase/AdMob, keine unnötigen Berechtigungen. Cloud Auto Backup bleibt über `android:allowBackup="false"`, `backup_rules.xml` und `data_extraction_rules.xml` ausgeschlossen; lokale direkte Geräteübertragung (`<device-transfer>`) ab Android 12 ist explizit geregelt.
- **Abhängigkeiten:** Minimal halten (kein Hilt/Dagger, kein Retrofit, kein `material-icons-extended`). Icons liegen schlank in `designsystem/icons/TrainSammlerIcons.kt`.
- **Signing:** Keine Keystores (`.jks`, `.keystore`), `keystore.properties` oder Play-Secrets ins Repository aufnehmen. Produktive Signierung erfolgt erst in WP9 über GitHub Secrets.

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
