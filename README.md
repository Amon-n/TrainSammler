# TrainSammler

[![iOS 17+](https://img.shields.io/badge/iOS-17.0%2B-blue?style=flat-square)](https://developer.apple.com/ios/)
[![Swift 5](https://img.shields.io/badge/Swift-5-orange?style=flat-square)](https://swift.org/)
[![SwiftUI](https://img.shields.io/badge/UI-SwiftUI-purple?style=flat-square)](https://developer.apple.com/xcode/swiftui/)
[![SwiftData](https://img.shields.io/badge/Storage-SwiftData-green?style=flat-square)](https://developer.apple.com/documentation/swiftdata)
[![Version](https://img.shields.io/badge/Version-2.1-teal?style=flat-square)](ios/Info.plist)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square)](LICENSE)

Das „Autokennzeichen-Sammeln“ für den Bahnverkehr in Deutschland! **TrainSammler** ist eine native, offline-fähige Trainspotting-App zum Entdecken, Identifizieren und Sammeln von Zügen und Triebzugnummern (Tz) — inklusive interaktivem **DB-Bingo** für ICE- und IC-Fahrten.

> **Plattformstatus:**
> - **iOS (`ios/`):** Aktiv implementiert (**Version 2.1**, iOS 17+).
> - **Gemeinsame Datenbasis (`shared/`):** **Phase B auf `main` gemerged (`b70f76a`)** (Single Source of Truth für Katalog, Fotos, DB-Bingo, Regeln, Design-Tokens, Schemas & Golden Fixtures).
> - **Android (`android/`):** **WP4 gemerged (`6aba376`), WP5 gemerged via PR #4 (`d82dea9`), WP6a gemerged via PR #5 (`df9d726`); WP6b (Sichtungserfassung & Logbuch) auf `feature/android-spotting-logbook` umgesetzt und im unabhängigen Senior Review für die Integration abgenommen** (Version `2.1.0`; 183/183 ausgeführte Standardtests + 24/24 opt-in Screenshot-Exporte; physische Geräteabnahme steht vor einem Release noch aus). WP6c (Statistiken & Einstellungen), WP7 und WP8 folgen.

---

## Features (iOS 2.1)

- **Train-Dex mit 50 aktiven Katalogeinträgen:**
  - **19** Fernverkehr (u. a. ICE 1 bis ICE 3neo, ICE L, ICE T, IC 1/2, ÖBB Railjet, SBB Giruno, Siemens Vectron, Nightjet)
  - **18** Regionalverkehr (u. a. FLIRT, Talent 1/2, Desiro Classic/HC/ML, Mireo / Mireo Plus B, Coradia iLint BR 554, FLIRT Akku, BR 628/928, Regio-Shuttle RS1, Twindexx, KISS)
  - **7** S-Bahn (eigene Kategorie mit getrennter BR 423 und BR 430, BR 420, BR 481, BR 483/484, BR 474, BR 490)
  - **6** Sonder- & Testzüge (Regenbogen-ICE, Europa-ICE, BRD-ICE, Female ICE, ICE S, advanced TrainLab BR 605)
- **Fotografische Sammelkarten & persönliche Titelbilder:** 107 kuratierte Wikimedia-Commons-Aufnahmen mit Bildnachweisen; unentdeckte Züge erscheinen in klarem Schwarz-Weiß. Eigene Sichtungsfotos lassen sich als persönliches Titelbild im Train-Dex festlegen.
- **Schnell-Sichtung & „später bestimmen“:** Kamera oder Mediathek mit automatischer Bildkomprimierung, GPS-Standortstempel (mit Alterungsprüfung und manuellem Bahnhofs-Override für Tiefbahnhöfe/Tunnel) sowie Speichern ohne Baureihe (**0 XP** bis zur späteren Zuordnung im Logbuch).
- **Erweiterte Suche & Kategorie-Fortschritt:** Tokenisierte Suche über Baureihe, Name, Region, Betreiber, Antriebsart, Hersteller und Schlagwörter sowie streckenförmige Fortschrittsanzeige.
- **Gamification & 14 Achievements:** Bahn-XP mit 2×-Erstfund-Bonus, **+25 XP Triebzug-Bonus** (normalisierte Tz-Nummern), 5 Ränge und **14 Meilensteine** (inkl. Nahverkehr, S-Bahn, Dieseltriebwagen und alternative Antriebe).
- **DB-Bingo für ICE- und IC-Fahrten:** 240 Ereignisse in 8 Themenkategorien (inkl. Quellenangaben für alle 20 seltenen Felder), 3×3 / 4×4 / 5×5, *Alltagsnah* und *Chaos-Mix*, Einzel-Feld-Tausch, optionales Speichern im Logbuch und visuelle Share-Cards.
- **Logbuch, Karte & Share-Cards:** Durchsuchbares Logbuch im Fahrkarten-Design, interaktive MapKit-Karte, Altbestand-Klärung für v2.0 `BR 423 / 430` und hochauflösende Share-Cards.
- **Lokales JSON-Backup v2 (mit v1-Import):** Manueller Export/Import inkl. Fotos, offener Sichtungen, persönlicher Titelbilder und archivierter Bingo-Fahrten (atomarer Rollback bei Fehlern).
- **100 % lokal & offline:** Kein Backend, kein Benutzerkonto, kein Tracking, keine Werbung.

---

## Repository-Struktur (Monorepo)

```text
trainsammler/
├── .github/workflows/       # ci-shared.yml, ci-ios.yml, ci-android.yml (pfadgefiltert + Gates) & release-ios.yml (Tag/manuell)
├── ios/                     # Native iOS-App (SwiftUI, SwiftData, Tests, Fastlane, Gemfile)
│   ├── App/                 # App-Lifecycle, ModelContainer & Pre-Seeding
│   ├── Models/              # SwiftData-Schema, SharedResourceLoader, Katalogmetadaten, Enums & Bingo-Logik
│   ├── Services/            # DataSeeder, SpottingService, BackupService, LocationManager, ImageCompressor
│   ├── ViewModels/          # QuickSpotViewModel, BingoViewModel, StatsViewModel
│   ├── Views/               # Screens, DesignSystem/ & Components/
│   ├── Assets.xcassets/     # AppIcon, 107 Katalogbilder & 5 aus shared/ synchronisierte JSON-Datasets
│   ├── SharedSyncManifest.json # Generiertes Drift-Manifest (225 verwaltete Dateien)
│   ├── trainSammlerTests/   # XCTest-Suite (Migration, Backup, Standort, Stats, Cover)
│   ├── trainSammler.xcodeproj/
│   ├── fastlane/            # TestFlight-Deployment (Appfile, Fastfile)
│   ├── Gemfile              # Ruby/Bundler für iOS-Fastlane
│   ├── Info.plist
│   └── AGENTS.md
├── android/                 # Native Android-App (WP4/WP5/WP6a gemerged, WP6b auf feature/android-spotting-logbook)
├── shared/                  # Single Source of Truth (Phase B auf feature/shared-catalog)
│   ├── catalog/             # trains.json (50 Züge + Legacy), photos.json (107 Fotos, 34 focalPoints)
│   ├── assets/trains/       # 107 lizenzierte JPEG-Quelldateien
│   ├── bingo/               # incidents.json (240 ICE/IC-Ereignisse)
│   ├── rules/               # gamification.json (XP, 5 Ränge, Bingo-Quoten, 14 Achievements)
│   ├── design/              # tokens.json (Farben, Gradients, Spacing, Radius, Shadow, Motion)
│   ├── schemas/             # JSON Schema Draft 2020-12 (inkl. backup-v2.schema.json)
│   ├── fixtures/            # Golden Test Fixtures (G01–G12 & bingo_invariants.json)
│   ├── AGENTS.md
│   └── README.md
├── scripts/
│   ├── shared/              # validate_shared.py, sync_assets.py, test_shared_tooling.py (Python 3 Stdlib)
│   ├── ios/                 # generate_project.py, bingo-check/, fetch_v2_1_images.py
│   └── archive/             # Historische v1.x-Skripte (nicht Teil aktiver Builds)
├── docs/                    # Architektur, Daten-Spec, Feature-Parität, Tests & Migration
├── AGENTS.md                # Zentrale Richtlinien für Entwickler & KI-Agenten
├── CHANGELOG.md             # Nachvollziehbare Änderungshistorie
├── ATTRIBUTION.md           # Vollständige Creative-Commons-Bildnachweise
├── PRIVACY.md               # Datenschutzerklärung
└── LICENSE                  # MIT-Lizenz
```

Weiterführende Dokumentation:
- [docs/architecture/ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md)
- [docs/architecture/SHARED_DATA_SPECIFICATION.md](docs/architecture/SHARED_DATA_SPECIFICATION.md)
- [docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md](docs/architecture/ANDROID_IMPLEMENTATION_PLAN.md)
- [docs/design/FEATURE_PARITY.md](docs/design/FEATURE_PARITY.md)
- [docs/releases/REPOSITORY_MIGRATION.md](docs/releases/REPOSITORY_MIGRATION.md)
- [docs/testing/README.md](docs/testing/README.md)

---

## Schnellstart (iOS)

### Voraussetzungen
- macOS mit Xcode (iOS 17.0+ SDK oder neuer)
- Python 3.10+ (reine Standardbibliothek — für `scripts/shared/*` und `scripts/ios/generate_project.py`)

### Öffnen in Xcode
```bash
git clone https://github.com/Amon-n/TrainSammler.git
cd TrainSammler
open ios/trainSammler.xcodeproj
```

### Shared-Daten prüfen & synchronisieren

Produktdaten werden ausschließlich unter `shared/` bearbeitet und anschließend deterministisch nach `ios/` und `ATTRIBUTION.md` synchronisiert:

```bash
# 1. Shared-Schemas, Assets, SHA-256, Lizenzen & Invarianten validieren
python3 scripts/shared/validate_shared.py

# 2. Synchronisation nach ios/Assets.xcassets/, ATTRIBUTION.md & ios/SharedSyncManifest.json
python3 scripts/shared/sync_assets.py

# 3. Nur Drift-Check (ohne Schreibzugriff, auch in CI)
python3 scripts/shared/sync_assets.py --check

# 4. Tooling-Tests inkl. Negativtests ausführen
python3 scripts/shared/test_shared_tooling.py --require-shared
```

### Build & Tests über die Befehlszeile

```bash
# 1. Bingo-Katalog & Brettgenerator prüfen (6.000 Bretter & Feldtausche)
swiftc -module-cache-path /tmp/clang-module-cache \
  ios/Models/BingoItem.swift scripts/ios/bingo-check/main.swift -o /tmp/bingo-check \
  && /tmp/bingo-check

# 2. Unit-Test-Suite (ressourcenschonend auf Apple Silicon)
xcodebuild test -project ios/trainSammler.xcodeproj -scheme trainSammler \
  -destination "platform=macOS,variant=Designed for iPad" \
  -derivedDataPath /tmp/trainsammler_dd

# 3. Unsignierter Release-Build (iOS)
xcodebuild build -project ios/trainSammler.xcodeproj -scheme trainSammler \
  -configuration Release -sdk iphoneos -destination "generic/platform=iOS" \
  -derivedDataPath /tmp/trainsammler_dd CODE_SIGNING_ALLOWED=NO

# 4. Xcode-Projekt regenerieren (nach Dateiänderungen in ios/)
python3 scripts/ios/generate_project.py
```

---

## Schnellstart (Android, WP4 Foundation)

Details zu Entwicklungsumgebung, installierten Versionen, Gradle-Limits und ADB-Installation stehen in [android/README.md](android/README.md):

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
cd android

# Unit-Tests, Lint, Debug-APK & unsignierte Release-APK (sequenziell)
./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --stacktrace

# Daemon beenden (8-GB-RAM-Schutz)
./gradlew --stop
```

---

## Datenschutz, Bildnachweise & Lizenz

- **Datenschutz:** Keine Server, kein Tracking, keine Werbung, keine Konten. Details siehe [PRIVACY.md](PRIVACY.md) sowie in den App-Einstellungen ([ios/Views/SettingsView.swift](ios/Views/SettingsView.swift)).
- **Bildnachweise:** Alle 107 Katalogfotos stammen von **Wikimedia Commons** unter freien Creative-Commons-Lizenzen (CC BY, CC BY-SA, CC0, Public Domain). Vollständige Nachweise siehe [ATTRIBUTION.md](ATTRIBUTION.md).
- **Lizenz:** Der Quellcode steht unter der **MIT-Lizenz** ([LICENSE](LICENSE)).
