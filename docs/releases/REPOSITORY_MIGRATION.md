# Repository-Migrationsplan (`docs/releases/REPOSITORY_MIGRATION.md`)

Dokumentiert die sichere Überführung der bestehenden iOS-App in ein Monorepo (**Phase A**) sowie die geplante Datenextraktion (**Phase B**).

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

## 2. Phase B – Geplante Extraktion nach `shared/` (`feature/shared-catalog`)

Startet erst nach Merge und grünem `ci-ios.yml`-Lauf von Phase A:
1. JSON-Schemas unter `shared/schemas/` anlegen.
2. Katalog, Fotometadaten inkl. 34 `focalPoint`-Werte, 240 Bingo-Ereignisse, Gamification-Tabellen, Design-Tokens und 107 JPEGs nach `shared/` exportieren.
3. `scripts/shared/validate_shared.py`, `sync_assets.py` (inkl. `--check`), `generate_attribution.py` und `.github/workflows/ci-shared.yml` hinzufügen.
4. Golden Test Fixtures unter `shared/fixtures/` anlegen.
5. iOS-Loader (`TrainCatalogMetadata`, `TrainImageFraming`, `BingoCatalog`) auf `shared/` umstellen, ohne bestehende v2.0→v2.1-Migrations- oder Backup-v2-Tests zu ändern.
