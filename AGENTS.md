# AGENTS.md – TrainSammler Monorepo

Diese Datei ist die verbindliche Arbeitsanleitung für alle Entwickler und KI-Agenten im TrainSammler-Repository. Lies sie vollständig, bevor du Änderungen vornimmst.

## 1. Projektziel & Plattformen

- **Projekt:** TrainSammler — native, offline-fähige Trainspotting- und Sammler-App für den Bahnverkehr im deutschsprachigen Raum inklusive **DB-Bingo** für ICE- und IC-Fahrten.
- **iOS (`ios/`):** **Implementiert (Version 2.1)** — Swift 5, SwiftUI (`@Observable`), SwiftData, iOS 17+, Bundle-ID `de.amon.trainSammler`, Xcode & Fastlane.
- **Android (`android/`):** **WP4 gemerged (`6aba376`), WP5 gemerged via PR #4 (`d82dea9`), WP6a gemerged via PR #5 (`df9d726`); WP6b (Sichtungserfassung & Logbuch) umgesetzt und im unabhängigen Android Senior Review (`06`) abgenommen auf `feature/android-spotting-logbook`** (Startversion `2.1.0`) — Kotlin, Jetpack Compose, Material 3, Navigation Compose, Room (`2.7.2` + KSP, `exportSchema = true`), DataStore Preferences (`1.1.7`, getrennt für `bingo_preferences` und `train_dex_preferences`), `PhotoFileStore`, `SpottingImageProcessor`, `SpottingLocationProvider`, Domain-Logik, DB-Bingo-Engine, Train-Dex (A+B), Zugdetailansicht, Schnellsichtung (Bottom-Sheet + `+`-Langdruck, System-Kamera/`FileProvider`, Photo Picker, optionaler Vordergrund-Standort) & Logbuch (Tagesgruppen, Filter `Alle`/`Unbestimmt`/`Altbestand`, Suche, Unbestimmt/BR 423/430, Prozess-Tod-sichere Details/Bearbeitung), manuelle DI (`AppContainer`), `minSdk 26`, `targetSdk 36`, Application-ID `de.amon.trainsammler` (Debug: `de.amon.trainsammler.debug`). Statistiken & Einstellungen (WP6c), Bingo-UI/Backup (WP7) und Karte (WP8) folgen.
- **Gemeinsame Datenbasis (`shared/`):** **Phase B umgesetzt und auf `main` gemerged (`b70f76a`)** — Single Source of Truth für Katalog, Fotos, Bingo-Ereignisse, Regeln, Design-Tokens, Schemas und Golden Test Fixtures.

## 2. Repository-Struktur

```text
.github/workflows/   # Pfadgefilterte CI-Prüfungen (ci-shared.yml, ci-ios.yml, ci-android.yml) & explizite Release-Workflows
ios/                 # Bestehende native iOS-App (inkl. fastlane/, Gemfile, Tests, SharedSyncManifest.json, ios/AGENTS.md)
android/             # Native Android-App (WP4/WP5/WP6a gemerged, WP6b auf feature/android-spotting-logbook, inkl. android/AGENTS.md)
shared/              # Single Source of Truth (Katalog, Fotos, Bingo, Regeln, Tokens, Schemas, Fixtures, shared/AGENTS.md)
scripts/shared/      # Validierungs-, Sync- & Test-Skripte (validate_shared.py, sync_assets.py, test_shared_tooling.py)
scripts/ios/         # Aktive iOS-Skripte (generate_project.py, bingo-check/, fetch_v2_1_images.py)
scripts/archive/     # Historische v1.x-Skripte (nicht Teil aktiver Builds/CI)
docs/                # Architektur, Design-Parität, Feature-Specs, Tests, Migration & Releases
```

Details siehe [docs/architecture/ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md) und [docs/releases/REPOSITORY_MIGRATION.md](docs/releases/REPOSITORY_MIGRATION.md).

## 3. Verbindliche Produkt- & Datenschutzgrundsätze

- **Kein Backend, keine Benutzerkonten, kein Tracking, keine Werbung.**
- **100 % offline nutzbare Kernfunktionen.** Optionale System-/Kartendienste (Reverse-Geocoding, Kartenkacheln) müssen immer sauber degradieren (Koordinaten / manuelle Ortsangabe).
- **Datenschutz zuerst:** Alle Sichtungen, Fotos, Notizen und Bingo-Spiele verbleiben lokal auf dem Gerät. Auf Android bleibt Cloud Auto Backup deaktiviert; lokale direkte Geräteübertragung darf unterstützt werden.
- **Kartenlösung (Android, geplant):** MapLibre Native + OpenFreeMap als bevorzugte Option, vorbehaltlich einer technischen Datenschutzprüfung vor der Veröffentlichung.
- **Gleiche Produktidentität, native UX:** Signalrot (`#EC0016`), Light & Dark Mode, Monochrom für unentdeckte Züge, Ticket-Ästhetik, ruhiges DB-Bingo.
- **Gemeinsame fachliche Produktversion** über beide Plattformen (iOS `2.1`, geplante Android-Startversion `2.1.0`) bei **unabhängigen technischen Buildnummern** (`CURRENT_PROJECT_VERSION` vs. `versionCode`).
- **Unabhängige Releases:** Kein automatischer TestFlight- oder Play-Release bei einem normalen Push auf `main`.

## 4. Verbindliche Fachregeln (nicht verhandelbar)

- **Keine destruktiven Datenmigrationen:** Bestehende Nutzerbestände (UUIDs, Fotos, Notizen, Triebzugnummern, XP, Achievements, Bingo-Spiele) müssen bei jedem Upgrade erhalten bleiben.
- **Stabile `catalogID`s:** Bestehende IDs (z. B. `ice_3neo`, `s_bahn_br423`, `s_bahn_br430`) dürfen niemals willkürlich umbenannt werden.
- **Altbestand `legacy_s_bahn_423_430`:** Nur Migrations-Platzhalter, niemals aktiver Katalogeintrag oder Ziel für neue Sichtungen.
- **Unbestimmte Sichtungen:** Neue offene Sichtungen (`isPendingIdentification == true`) ergeben **0 XP** bis zur Zuordnung. Verwaiste v2.0-Alteinträge (`trainModel == nil && !isPendingIdentification`) behalten **50 XP**.
- **DB-Bingo:** Bleibt ausschließlich für **ICE- und IC-Fahrten** konzipiert.
- **Backup-Kompatibilität:** Backup-Schema v2 (mit v1-Import) muss plattformübergreifend kompatibel bleiben. In UI/Doku keine Sicherung nicht exportierter Felder versprechen (laufende Bingo-Partie, `didCelebrateRare`, App-Einstellungen).
- **Single Source of Truth (`shared/`):** Alle Änderungen an Produktdaten (Züge, Fotos, `focalPoint`s, Bingo-Ereignisse, Gamification-Regeln, Design-Tokens, Schemas, Fixtures) erfolgen **ausschließlich** unter `shared/`, gefolgt von `python3 scripts/shared/validate_shared.py` und `python3 scripts/shared/sync_assets.py`. Generierte Datasets (`TrainCatalog`, `PhotoCatalog`, `BingoCatalog`, `GamificationRules`, `DesignTokens`), die 107 `.imageset`s, `ATTRIBUTION.md` und `ios/SharedSyncManifest.json` dürfen **niemals** manuell editiert werden.

## 5. Verantwortlichkeiten & Grenzen automatischer Änderungen

- **Keine eigenmächtige Erweiterung des Feature-Umfangs.** Nur innerhalb des beauftragten Arbeitspakets arbeiten.
- **Keine konkurrierenden Änderungen:** Daten-/Schemaänderungen in `shared/` getrennt von plattformspezifischen Features umsetzen.
- **Vertraulichkeit:** Keine Zertifikate, Keystores, `.p12`, `.p8`, `.jks` oder Secrets ins Repository aufnehmen.
- **Lokale Referenzen:** `generated_images/` ist lokal ungetrackt/ignoriert — niemals löschen, verschieben oder committen.
- **Bestehende Worktrees & fremde Änderungen** nicht ohne Auftrag anfassen.

## 6. Hardware- & Ressourcenregeln (8 GB RAM)

- Keine parallelen `xcodebuild`- oder `./gradlew`-Läufe starten.
- Keinen iOS-Simulator oder Android-Emulator ohne ausdrücklichen Auftrag starten.
- iOS-Tests lokal bevorzugt mit `-destination "platform=macOS,variant=Designed for iPad"`.
- Zukünftige Android-Entwicklung ressourcenschonend über CLI + physisches Testgerät + GitHub Actions CI.

## 7. Test-, Dokumentations- & Release-Pflichten

- **Ehrlichkeit bei Tests:** Durchgeführte und nicht durchgeführte Tests sowie lokale YAML-Validierung vs. echte GitHub-Actions-Läufe immer ausdrücklich unterscheiden.
- **Dokumentation aktuell halten:** Bei Architektur-, Pfad- oder Release-Änderungen betroffene Dateien unter `README.md`, `CHANGELOG.md` und `docs/` aktualisieren.
- **Keine Veröffentlichung ohne ausdrückliche Freigabe:** Keine Pushes auf `main`, keine Release-Tags (`ios-v*`, `android-v*`), keine TestFlight-/Play-Uploads und keine Änderungen an Repository-Einstellungen oder Secrets ohne explizite Autorisierung.

## 8. Weiterführende Dokumente

- Plattformspezifische iOS-Regeln: [ios/AGENTS.md](ios/AGENTS.md)
- Plattformspezifische Android-Regeln: [android/AGENTS.md](android/AGENTS.md)
- Verbindliche Regeln für `shared/`: [shared/AGENTS.md](shared/AGENTS.md)
- Architekturüberblick: [docs/architecture/ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md)
- Gemeinsame Daten- & Backup-Spezifikation: [docs/architecture/SHARED_DATA_SPECIFICATION.md](docs/architecture/SHARED_DATA_SPECIFICATION.md)
- Android-Implementierungsplan: [docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md](docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md)
- Design- & Feature-Parität: [docs/design/FEATURE_PARITY.md](docs/design/FEATURE_PARITY.md)
- Migrationsplan: [docs/releases/REPOSITORY_MIGRATION.md](docs/releases/REPOSITORY_MIGRATION.md)
- Testübersicht: [docs/testing/README.md](docs/testing/README.md)
- Feature-Spec-Vorlage: [docs/product/TEMPLATE.md](docs/product/TEMPLATE.md)
