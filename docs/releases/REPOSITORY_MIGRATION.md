# Repository-Migrationsplan (`docs/releases/REPOSITORY_MIGRATION.md`)

Dokumentiert die sichere Überführung der bestehenden iOS-App in ein Monorepo (**Phase A**, gemerged via PR #1 `e866c55`) sowie die Datenextraktion nach `shared/` (**Phase B**, umgesetzt auf `feature/shared-catalog`, noch nicht auf `main` gemerged).

---

## 1. Phase A – Reine Umstrukturierung nach `ios/` (`refactor/monorepo`)

### Grundsätze
- Keine Änderung an Bundle-ID (`de.amon.trainSammler`), Team, `MARKETING_VERSION` (`2.1`), SwiftData-Schema, Assets, Swift-Logik oder Tests.
- Strikt getrennte Commits: Dokumentation → `.gitignore` → reine `git mv`-Verschiebung → Skript-Pfadanpassung → CI/CD-Migration → ggf. Abschlusskorrekturen.
- `generated_images/` bleibt ungetrackt und wird über `.gitignore` geschützt.
- Vier veraltete v1.x-Skripte werden unter `scripts/archive/` archiviert (nicht gelöscht).

### Commit-Reihenfolge
1. **Dokumentation & Projektregeln:** `AGENTS.md`, `README.md` (v2.1), `CHANGELOG.md`, `android/README.md`, `shared/README.md`, `docs/**`.
2. **`.gitignore`:** Erweiterung für Xcode, Fastlane, Android/Gradle (Gradle Wrapper bleibt versionierbar!), Signing-Dateien, temporäre Artefakte und `generated_images/`.
3. **Reine Dateiverschiebungen (`git mv`):**
   - `App`, `Models`, `Services`, `ViewModels`, `Views`, `Assets.xcassets`, `Info.plist`, `trainSammlerTests`, `trainSammler.xcodeproj`, `fastlane`, `Gemfile` → `ios/`
   - `scripts/generate_project.py`, `scripts/bingo-check`, `scripts/fetch_v2_1_images.py` → `scripts/ios/`
   - `scripts/curate_train_images.py`, `scripts/download_train_images.py`, `scripts/generate_curated_data.py`, `scripts/curated_metadata.json` → `scripts/archive/`
4. **Skript-Pfadauflösung & `ios/AGENTS.md`:** Arbeitsverzeichnisunabhängige Pfade in `scripts/ios/*`, `scripts/archive/README.md`, `ios/AGENTS.md`.
5. **CI/CD-Migration:** `.github/workflows/testflight.yml` ersetzen durch:
   - `.github/workflows/ci-ios.yml` (pfadgefilterte Build-/Test-Prüfung + stabiler Gate-Job `iOS CI Gate`)
   - `.github/workflows/release-ios.yml` (ausschließlich Tags `ios-v*` oder `workflow_dispatch`, mit Ubuntu-Preflight-Job für `HEAD == origin/main`-Prüfung, Verifikation eines grünen `ci-ios.yml`-Laufs inkl. ausgeführtem Job `iOS Build, Tests & Release Check`, Duplikatschutz desselben Commits mit expliziten Opt-ins `allow_rerelease`/`allow_older_main_commit`, `concurrency`-Schutz und Keychain-Cleanup).

### Erforderliche GitHub-Einstellungen nach Merge von Phase A
- **Branch Protection für `main`:**
  - Pull Requests verpflichtend vor Merge.
  - Required Status Check: **`iOS CI Gate`** (nicht `ios-build-and-test`, da der Gate-Job auch bei reinen Doku-/Android-PRs zuverlässig abschließt!).
  - Keine Force Pushes / keine Löschung von `main`.
- **Optional:** Tag-Protection-Regel für `ios-v*` (und später `android-v*`), damit nur autorisierte Maintainer Release-Tags anlegen können.
- **Secrets (unverändert belassen):** `BUILD_CERTIFICATE_BASE64`, `P12_PASSWORD`, `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY_CONTENT`.

### Rollback-Plan (Phase A)
- **Vor Merge nach `main`:** `git checkout main && git branch -D refactor/monorepo`.
- **Einzelne Schritte rückgängig machen:** `git revert <commit-sha>` auf `refactor/monorepo`.
- **Nach Merge nach `main`:** `git revert -m 1 <merge-sha>` per PR — weil weder Bundle-ID noch SwiftData-Schema geändert wurden, besteht kein Datenverlustrisiko für bestehende iOS-Installationen.

---

## 2. Phase B – Extraktion nach `shared/` (`feature/shared-catalog`)

> **Status:** Auf Branch `feature/shared-catalog` umgesetzt (noch **nicht** auf `main` gemerged). Basis war der Merge von Phase A (`e866c55`, PR #1).

1. JSON-Schemas (Draft 2020-12) unter `shared/schemas/` angelegt (`train`, `photo`, `bingo`, `gamification`, `tokens`, `backup-v2`).
2. Katalog (50 aktive Baureihen + `legacyPlaceholder` + 33 Legacy-Mappings), Fotometadaten (107 Fotos inkl. 34 `focalPoint`-Overrides & SHA-256), 240 Bingo-Ereignisse, Gamification-Tabellen, Design-Tokens und 107 byte-identische JPEGs nach `shared/` exportiert.
3. Reine Python-3.10+-Standardbibliothek-Skripte unter `scripts/shared/` hinzugefügt: `validate_shared.py`, `sync_assets.py` (inkl. `--check`, `ios/SharedSyncManifest.json` und deterministischer **`ATTRIBUTION.md`-Generierung** — **kein** separates `generate_attribution.py`-Skript) sowie `test_shared_tooling.py` (28 Unit- & Negativtests).
4. `.github/workflows/ci-shared.yml` (mit Gate-Job **`Shared CI Gate`**) hinzugefügt und `.github/workflows/ci-ios.yml` um `validate_shared.py` sowie `sync_assets.py --check` erweitert.
5. Golden Test Fixtures (**G01–G12** und `bingo/bingo_invariants.json`) unter `shared/fixtures/` angelegt.
6. iOS-Loader über `ios/Models/SharedResourceLoader.swift` angebunden (`TrainCatalogMetadata`, `TrainImageView`, `BingoItem`, `BingoGame`, `BingoViewModel`, `StatsViewModel`, `Enums`, `SpottedTrain`, `TrainModel+Identification`, `AppTheme`, `DataSeeder`).
7. **Nach Merge nach `main`:** **`Shared CI Gate`** zusätzlich als Required Status Check in der Branch Protection von `main` eintragen.
