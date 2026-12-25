# iOS – Plattformspezifische Hinweise (`ios/AGENTS.md`)

Ergänzt die zentralen Regeln in [../AGENTS.md](../AGENTS.md) für alle Arbeiten unter `ios/` und `scripts/ios/`.

## Technische Leitplanken

- **Ziel:** iOS 17.0+, Swift 5, SwiftUI mit `@Observable` (kein neues `ObservableObject`/Combine), SwiftData.
- **Unveränderbare Kennungen:** Bundle-ID `de.amon.trainSammler`, Team `79T386JC4J`, Test-Target `de.amon.trainSammlerTests`.
- **Shared-Ressourcen & Sync (Phase B, `feature/shared-catalog`):** Die 5 JSON-Datasets (`TrainCatalog`, `PhotoCatalog`, `BingoCatalog`, `GamificationRules`, `DesignTokens`) und die 107 Katalog-JPEGs in `ios/Assets.xcassets/` (sowie `ATTRIBUTION.md` und `ios/SharedSyncManifest.json`) werden deterministisch über `python3 scripts/shared/sync_assets.py` aus `shared/` synchronisiert — **niemals manuell editieren**. Das Laden in Swift erfolgt zentral über `ios/Models/SharedResourceLoader.swift` (inkl. `SharedIconResolver` & `SharedColorResolver`).
- **SwiftData-Lightweight-Migration:** Neue Stored Properties auf `@Model`-Klassen brauchen **immer** Inline-Defaults; destruktive Änderungen oder Schema-Resets sind unzulässig.
- **Xcode-Projekt:** Nach dem Hinzufügen, Umbenennen oder Entfernen von Swift-Dateien unter `ios/` zwingend `python3 scripts/ios/generate_project.py` ausführen und `git diff ios/trainSammler.xcodeproj` prüfen.
- **`#if DEBUG`-Disziplin:** Demo-Harnesses (`DemoLaunchHarness`, `-demoState`, `-demoTab`, `-demoCategory`, `-demoSheet`, `-verifyUpgradeReport`) müssen strikt in `#if DEBUG` bleiben und dürfen niemals im Release-Binary landen.
- **`LocationManager`:** Bei neuer Anfrage, Fehler oder Berechtigungsentzug niemals alte Koordinaten oder Ortsnamen beibehalten (`freshLocation` / `freshPlaceName`).
- **Bilder & Cache:** Bei Fotoänderung oder -löschung `ImageCompressor.invalidateThumbnail(id:)` auslösen.
- **Fastlane:** Läuft im Arbeitsverzeichnis `ios/` (`ios/Gemfile`, `ios/fastlane/Fastfile`). Das `MARKETING_VERSION`-Format in `ios/trainSammler.xcodeproj/project.pbxproj` muss mit der Fastfile-Regex kompatibel bleiben.

## Lokale Prüfkommandos (8 GB RAM, kein Simulator erforderlich)

```bash
# Shared-Daten & Sync-Drift prüfen (keine externen Abhängigkeiten)
python3 scripts/shared/validate_shared.py
python3 scripts/shared/sync_assets.py --check
python3 scripts/shared/test_shared_tooling.py --require-shared

# Bingo-Check (arbeitsverzeichnisunabhängig)
swiftc -module-cache-path /tmp/clang-module-cache \
  ios/Models/BingoItem.swift scripts/ios/bingo-check/main.swift -o /tmp/bingo-check \
  && /tmp/bingo-check

# Unit- & Migrations-Tests
xcodebuild test -project ios/trainSammler.xcodeproj -scheme trainSammler \
  -destination "platform=macOS,variant=Designed for iPad" \
  -derivedDataPath /tmp/trainsammler_dd

# Unsignierter Release-Build
xcodebuild build -project ios/trainSammler.xcodeproj -scheme trainSammler \
  -configuration Release -sdk iphoneos -destination "generic/platform=iOS" \
  -derivedDataPath /tmp/trainsammler_dd CODE_SIGNING_ALLOWED=NO
```
