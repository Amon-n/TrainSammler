# Android (`android/`)

> **Status: Geplant — noch nicht implementiert.**

Dieses Verzeichnis ist für die zukünftige native Android-App von **TrainSammler** reserviert.

## Bestätigte Zielvorgaben

- **Technologie:** Kotlin, Jetpack Compose, Material 3, Room, Coroutines/Flow, Gradle Kotlin DSL.
- **Application-ID:** `de.amon.trainsammler` (Debug: `de.amon.trainsammler.debug`).
- **SDK-Ziele (geplant):** `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`.
- **Geplante Startversion:** `2.1.0` (gemeinsame fachliche Produktversion mit iOS; unabhängiger technischer `versionCode`).
- **Karte (bevorzugt):** MapLibre Native + OpenFreeMap, vorbehaltlich einer technischen Datenschutzprüfung vor Veröffentlichung.
- **Datenschutz & Backup:** Kein Cloud Auto Backup (`android:allowBackup="false"`, `<cloud-backup>` ausgeschlossen); lokale direkte Geräteübertragung (`<device-transfer>`) darf unterstützt werden.
- **Entwicklungsmodell:** Ressourcenschonende CLI-basierte Entwicklung ohne lokalen Emulator auf 8-GB-RAM-Systemen (physisches Android-Testgerät + GitHub Actions CI).

Weiterführende Planung:
- [docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md](../docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md)
- [docs/design/FEATURE_PARITY.md](../docs/design/FEATURE_PARITY.md)
- [docs/architecture/SHARED_DATA_SPECIFICATION.md](../docs/architecture/SHARED_DATA_SPECIFICATION.md)
