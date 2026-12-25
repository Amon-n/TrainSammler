# Changelog

Alle wesentlichen Änderungen an **TrainSammler** basieren auf der verifizierbaren Git-Historie. Plattformübergreifende Produktversionen werden künftig nach Plattform (`[iOS]`, `[Android]`, `[Shared]`, `[Repo/CI]`) getrennt aufgeführt.

## [Unreleased]

### [Repo/CI]
- Monorepo-Migration Phase A (`refactor/monorepo`): Bestehendes iOS-Projekt per `git mv` nach `ios/` verschoben.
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
