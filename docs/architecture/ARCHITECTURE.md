# TrainSammler – Cross-Platform-Architektur (`docs/architecture/ARCHITECTURE.md`)

Dieses Dokument beschreibt den **aktuellen Ist-Stand (iOS 2.1)** sowie die **beschlossene Zielarchitektur** für das gemeinsame Monorepo mit nativer iOS- und geplanter nativer Android-App.

> **Status-Kennzeichnung:**
> - **Implementiert:** Bestehende iOS-App (Version 2.1) unter `ios/`, Phase-A-Monorepo-Struktur (`e866c55`), Phase B (`shared/`, `scripts/shared/`, `ci-shared.yml`, iOS-Anbindung, gemerged auf `main` in `b70f76a`), Android-Grundgerüst **WP4** (`6aba376`) und Android Data & Domain Core **WP5** (`d82dea9`) auf `main` sowie **WP6a** (Designsystem, Navigation, Train-Dex & Zugdetailansicht) auf Branch `feature/android-core-ui`.
> - **Beschlossene Zielarchitektur:** Verbindliche Entscheidungen für die kommenden Phasen.
> - **Geplant:** Noch nicht umgesetzte Android-Arbeitspakete (WP6b–WP9).
> - **Offen:** Vor Implementierung bzw. Release noch abschließend zu klären.

---

## 1. Übersicht & Ist-Stand (iOS 2.1)

- **Plattform:** iOS 17.0+, Swift 5, SwiftUI (`@Observable`), SwiftData, MVVM-orientierte Architektur.
- **Bundle-ID:** `de.amon.trainSammler` (Test-Target: `de.amon.trainSammlerTests`).
- **Umfang:** 50 aktive Katalogeinträge (19 Fernverkehr, 18 Regionalverkehr, 7 S-Bahn, 6 Sonder- & Testzüge), 107 lizenzierte Wikimedia-Commons-Aufnahmen, 14 Achievements, 240 DB-Bingo-Ereignisse, Backup-Schema v2 (mit v1-Import), XCTest-Suite (29 Tests, davon 1 optionaler visueller Exporttest).
- **Datenspeicherung:** 100 % lokal via SwiftData (`@Attribute(.externalStorage)` für Nutzerfotos); kein eigenes Backend, kein Benutzerkonto, kein Tracking, keine Werbung.

## 2. Beschlossene Architekturentscheidungen

| Entscheidung | Vorgabe | Status |
| --- | --- | --- |
| Repository-Modell | Ein gemeinsames GitHub-Monorepo (`ios/`, `android/`, `shared/`, `scripts/`, `docs/`) | Beschlossen (Phase A umgesetzt) |
| iOS-Plattform | Bestehende native App mit SwiftUI und SwiftData bleibt erhalten (kein Flutter / React Native / KMP) | Beschlossen |
| Android-Plattform | Native App mit Kotlin, Jetpack Compose, Material 3 und Room (Einzelmodul `:app`, manuelle DI) | Beschlossen (WP4 Foundation auf `feature/android-foundation` umgesetzt; Room ab WP5) |
| Android Application-ID | `de.amon.trainsammler` (Debug: `de.amon.trainsammler.debug`) | Beschlossen (unveränderbar nach Play-Upload) |
| Versionierung | Gemeinsame fachliche Produktversion (Android-Startversion **`2.1.0`**); unabhängige technische Buildnummern (`CURRENT_PROJECT_VERSION` vs. `versionCode`) | Beschlossen |
| Release-Prozess | Explizite Releases über Tags (`ios-v*` / `android-v*`) oder `workflow_dispatch`; **kein** automatisches Deployment bei normalem Push auf `main` | Beschlossen (für iOS umgesetzt) |
| Gemeinsame Datenbasis | Plattformunabhängige Inhalte unter `shared/` als Single Source of Truth + deterministischer Sync & CI-Drift-Check | Umgesetzt auf `feature/shared-catalog` (Phase B) |
| Geschäftsregeln | Keine eigene JSON-Regelsprache; Konfigurationsdaten in `shared/rules/`, native Logik in Swift & Kotlin, abgesichert über Golden Test Fixtures | Umgesetzt auf `feature/shared-catalog` (Phase B) |
| Android-Fotospeicher | Nutzerfotos als Dateien in `filesDir/spotting_photos/` statt Room-BLOBs (vermeidet SQLite-`CursorWindow`-Limits) | Beschlossen (geplant) |
| Android-Karte | **MapLibre Native + OpenFreeMap** bevorzugt, **vorbehaltlich späterer technischer Datenschutzprüfung** | Bevorzugt / Prüfung offen |
| Android-Backups | **Cloud Auto Backup ausgeschlossen** (`allowBackup="false"`, `<cloud-backup>` ausgeschlossen); **lokale direkte Geräteübertragung** (`<device-transfer>`) darf unterstützt werden | Beschlossen (geplant) |
| Alt-Skripte | Vier historische v1.x-Skripte unter `scripts/archive/` archiviert (nicht Teil aktiver Builds) | Beschlossen (umgesetzt) |
| Android-Entwicklungsumgebung | Ressourcenschonende CLI-basierte Entwicklung ohne lokalen Emulator auf 8-GB-RAM-Geräten; physisches Android-Testgerät + GitHub Actions CI | Beschlossen |

## 3. Klassifikation der bestehenden Komponenten

| Kategorie | Bestandteile (iOS) | Ziel im Monorepo |
| --- | --- | --- |
| Direkt plattformübergreifend | `incidents.json` (mit `iconKey` + `legacySfSymbol`), 107 JPEGs in `shared/assets/trains/`, `LICENSE`, `PRIVACY.md`, `ATTRIBUTION.md` (generiert) | Unter `shared/` (bzw. Root für Lizenz/Datenschutz/Attribution) auf `feature/shared-catalog` |
| In neutrale Datenformate extrahiert | `trains.json` (50 Baureihen + Legacy), `photos.json` (inkl. 34 `focalPoint`-Werte & SHA-256), `gamification.json` (XP/Ränge/Quoten/14 Achievements), `tokens.json` (Design-Tokens) + JSON-Schemas (`shared/schemas/`) | Unter `shared/` als Single Source of Truth auf `feature/shared-catalog` (synchronisiert nach `ios/Assets.xcassets/` via `sync_assets.py`) |
| Fachlich spezifiziert & nativ implementiert / geplant | `SharedResourceLoader`, `DataSeeder`, `SpottingService`, `BackupService`, `StatsCalculator`, `SpottedTrain.normalizedTz`, Token-AND-Suche, `BingoBoardGenerator`, Gewinnlinien, `LocationManager`-Zustandsmaschine, `ImageCompressor` | Swift (iOS) & künftig Kotlin (Android), abgesichert gegen `shared/fixtures/` (G01–G12 & `bingo_invariants.json`) |
| Ausschließlich iOS-spezifisch | `TrainSammlerApp.swift`, SwiftUI-Views, `CameraPickerView`, `ShareCardRenderer`, `Info.plist`, `trainSammler.xcodeproj`, `ios/SharedSyncManifest.json`, `fastlane/`, `Gemfile`, `scripts/ios/` | Verbleibt unter `ios/` bzw. `scripts/ios/` |

## 4. Zielstruktur des Monorepos

```text
trainsammler/
├── .github/workflows/       # ci-shared.yml, ci-ios.yml, release-ios.yml (später: ci-android.yml, release-android.yml)
├── ios/                     # Native iOS-App inkl. SharedResourceLoader, SharedSyncManifest.json, Tests, Xcode-Projekt, Fastlane, Gemfile, AGENTS.md
├── android/                 # Geplante native Android-App (Phase Android)
├── shared/                  # Single Source of Truth: catalog, assets, bingo, rules, design, schemas, fixtures (Phase B)
├── scripts/
│   ├── shared/              # validate_shared.py, sync_assets.py, test_shared_tooling.py (Python 3 Stdlib)
│   ├── ios/                 # Aktive iOS-Werkzeuge (generate_project.py, bingo-check/, fetch_v2_1_images.py)
│   ├── archive/             # Historische v1.x-Skripte
│   └── (android/)           # Ab Android-Start
├── docs/
│   ├── architecture/        # Architektur, Shared Data Spec, Android-Plan
│   ├── design/              # Designsystem & Feature-Parität
│   ├── product/             # Feature-Spezifikationen (TEMPLATE.md)
│   ├── testing/             # Teststrategie & manuelle Checklisten
│   └── releases/            # Migrationsplan & Release-Dokumentation
├── AGENTS.md
├── README.md
├── CHANGELOG.md
├── ATTRIBUTION.md
├── PRIVACY.md
└── LICENSE
```

## 5. Git-, CI/CD- & Release-Strategie

- **Branches:** `main` (immer buildbar), `refactor/monorepo`, `feature/shared-*`, `feature/ios-*`, `feature/android-*`, `fix/*`.
- **CI (pfadgefiltert mit zuverlässigem Gate):**
  - `.github/workflows/ci-shared.yml` (auf `feature/shared-catalog`) läuft bei PRs/Pushes auf `main` und `workflow_dispatch`, prüft betroffene Pfade (`shared/`, `scripts/shared/`, `ios/Assets.xcassets/`, `ios/SharedSyncManifest.json`, `ATTRIBUTION.md`, `ci-shared.yml`), führt `validate_shared.py`, `sync_assets.py --check` und `test_shared_tooling.py --require-shared` auf Ubuntu (Python 3.12) aus und schließt immer über den Gate-Job **`Shared CI Gate`** ab.
  - `.github/workflows/ci-ios.yml` läuft bei PRs/Pushes auf `main`, prüft geänderte Pfade in einem leichten Ubuntu-Job (`changes`), führt `ios-build-and-test` nur bei relevanten Änderungen aus (`ios/**`, `scripts/ios/**`, `scripts/shared/**`, `shared/**`, `ATTRIBUTION.md`, eigene Workflow-Dateien sowie `ci-shared.yml` / `release-ios.yml`), prüft darin zuerst `validate_shared.py` und `sync_assets.py --check` vor dem Xcode-Build und schließt immer über den Gate-Job **`iOS CI Gate`** ab (kein Branch-Protection-Deadlock bei Doku-/Android-PRs).
  - `.github/workflows/ci-android.yml` läuft bei PRs/Pushes auf `main` und `workflow_dispatch`, prüft betroffene Pfade (`android/**`, `shared/**`, `scripts/shared/**`, `scripts/android/**`, Android-Workflows — reine iOS-Änderungen überspringen den Build), führt `validate_shared.py`, `sync_assets.py --check`, Gradle Wrapper Validation, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug :app:assembleRelease` sowie APK-Inhalts-/Versions-/Berechtigungsprüfungen auf Ubuntu (JDK 17) aus und schließt über den Gate-Job **`Android CI Gate`** ab.
- **Releases (explizit & getrennt):**
  - `.github/workflows/release-ios.yml`: nur bei Tags `ios-v*` oder `workflow_dispatch` → Fastlane TestFlight-Upload.
  - Später `.github/workflows/release-android.yml`: nur bei Tags `android-v*` oder `workflow_dispatch` → signiertes AAB nach Google Play Internal Testing.
- **Secrets:** Ausschließlich in GitHub Secrets; keine Zertifikate, Keystores, `.p12`, `.p8` oder `.jks` im Repository.

## 6. Geplante Arbeitspakete

| WP | Beschreibung | Status |
| --- | --- | --- |
| WP0 | Dokumentation, `AGENTS.md`, `CHANGELOG.md`, aktualisierte `README.md` | Umgesetzt (`main`, PR #1 `e866c55`) |
| WP1 | Phase A: Umzug nach `ios/`, Skripte, `ci-ios.yml` & `release-ios.yml` | Umgesetzt (`main`, PR #1 `e866c55`) |
| WP2 | Phase B: Extraktion `shared/` (`trains`, `photos`, `incidents`, `gamification`, `tokens`, 107 Bilder) + Validierungs-/Sync-Skripte | Umgesetzt (`main`, `b70f76a`) |
| WP3 | Golden Test Fixtures (`shared/fixtures/`) + iOS-Anbindung an `shared/` + `ci-shared.yml` | Umgesetzt (`main`, `b70f76a`) |
| WP4 | Android-Grundgerüst (`android/`, Gradle, Theme, Navigation, DI, `shared/`-Pipeline, `ci-android.yml`) | Umgesetzt (`main`, PR #3 `6aba376`) |
| WP5 | Android Data & Domain (Room, Dateispeicher, Seeder, XP, Stats, Suche, Bingo + Golden-Tests) | Umgesetzt (`main`, PR #4 `d82dea9`) |
| WP6a | Android Designsystem, Navigation, Train-Dex (A+B) & Zugdetailansicht | Umgesetzt auf `feature/android-core-ui` |
| WP6b | Android Sichtungserfassung & Logbuch (inkl. Nachbestimmung & BR 423/430-Altbestand) | Geplant |
| WP6c | Android Statistiken (XP, Ränge, Achievements) & Einstellungen | Geplant |
| WP7 | Android DB-Bingo, Share-Cards & Backup v2/v1-Import/-Export | Geplant |
| WP8 | Android Karte (MapLibre + OpenFreeMap nach Datenschutzprüfung), Offline & Barrierefreiheit | Geplant |
| WP9 | Google Play Internal Testing, Signing, `release-android.yml`, Geräteabnahme | Geplant |

## 7. Offene Entscheidungen & Prüfungen

1. Technische Datenschutzprüfung von **MapLibre Native + OpenFreeMap** (inkl. Google Play Data Safety Form & `PRIVACY.md`-Ergänzung) vor WP8/WP9.
2. Klärung des Google-Play-Entwicklerkontos (Privat vs. Organisation wegen etwaiger geschlossener Testpflichten).
3. Festlegung des physischen Android-Testgeräts für USB-Debugging (kein Emulator auf 8-GB-RAM-Geräten).
4. Zeitpunkt der Aktualisierung von `actions/checkout` auf eine neuere Node-24-native Version (aktuell bekannte Deprecation-Warnung bei `@v4`).
