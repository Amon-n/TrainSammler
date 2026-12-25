# AGENTS.md – `shared/` (Single Source of Truth)

Diese Anleitung ergänzt die Root-[AGENTS.md](../AGENTS.md) für alle Änderungen an gemeinsamen Daten, Assets, Regeln, Design-Tokens und JSON-Schemas unter `shared/`.

## 1. Verbindliche Rolle

- `shared/` ist ab **Phase B** (`feature/shared-catalog`) die einzige verbindliche Quelle (*Single Source of Truth*) für alle plattformunabhängigen Inhalte von **TrainSammler** (iOS & Android).
- Alle generierten Dateien (`ios/Assets.xcassets/{TrainCatalog,PhotoCatalog,BingoCatalog,GamificationRules,DesignTokens}.dataset/`, die 107 `.imageset`s, `ATTRIBUTION.md` und `ios/SharedSyncManifest.json`) werden ausschließlich über `python3 scripts/shared/sync_assets.py` aktualisiert. Swift-Code (z. B. `TrainCatalogMetadata.swift`) liest zur Laufzeit über `ios/Models/SharedResourceLoader.swift` aus diesen Datasets.

## 2. Nicht verhandelbare Datenregeln

- **Stabile `catalogID`s:** Bestehende IDs in `shared/catalog/trains.json` dürfen niemals umbenannt oder für andere Baureihen wiederverwendet werden.
- **Altbestand-Platzhalter:** `legacy_s_bahn_423_430` bleibt ausschließlich in `legacyPlaceholder` und `legacy423430CatalogID` — **niemals** in `trains[]`.
- **Legacy-Fotoasset:** `et_423.jpg` bleibt ausschließlich mit `isLegacyAsset: true` in `shared/catalog/photos.json` erhalten (historische Kompatibilität), darf aber von keinem aktiven Zug referenziert werden.
- **Byte-Identität & SHA-256:** Jede Datei in `shared/assets/trains/*.jpg` muss exakt zu `sha256` in `shared/catalog/photos.json` passen. Keine Neu-Enkodierung ohne bewussten Auftrag.
- **Freie Lizenzen:** Jede `license` in `shared/catalog/photos.json` muss in `allowedLicenses` enthalten sein (nur CC BY, CC BY-SA, CC0 1.0, Public Domain; keine NC/ND, keine KI-Bilder).
- **Keine SF Symbols in `trains.json`:** In `shared/catalog/trains.json` sind ausschließlich plattformneutrale, in `shared/schemas/train.schema.json` (`x-sf-symbol-map`) definierte `iconKey`s erlaubt.
- **Keine stillen Änderungen an Bingo-Inhalten:** `shared/bingo/incidents.json` enthält exakt die kuratierten Ereignisse für **`ICE_IC_ONLY`**. Änderungen an Texten oder Regeln nur im expliziten Auftrag.
- **Gamification-Invarianten:**
  - `pendingIdentificationPoints` = `0`
  - `legacyUnlinkedFallbackPoints` = `50`
  - `firstCatchMultiplier` = `2`
  - `uniqueTzBonusPoints` = `25`
  - `bingo.eligibleTrainScope` = `"ICE_IC_ONLY"`
  - `bingo.bingoBonusXP` = `150`
- **Backup-Schema-Disziplin:** `shared/schemas/backup-v2.schema.json` und `shared/fixtures/` getrennt von Katalog-/Feature-Änderungen bearbeiten und nur abwärtskompatibel weiterentwickeln.

## 3. Pflicht-Checks vor dem Commit

1. Alle JSON-Dateien, Assets und Invarianten per `python3 scripts/shared/validate_shared.py` prüfen.
2. Synchronisationsstand gegen `ios/` und `ATTRIBUTION.md` per `python3 scripts/shared/sync_assets.py --check` prüfen (bzw. vorher `python3 scripts/shared/sync_assets.py` ausführen).
3. Bei Änderungen an Skripten oder Schemas zusätzlich `python3 scripts/shared/test_shared_tooling.py --require-shared` ausführen.
4. Referentielle Integrität (automatisch durch `validate_shared.py` abgedeckt):
   - Jeder `assetName` und jeder Eintrag in `galleryAssetNames` existiert in `photos.json` und als `.jpg` unter `assets/trains/`.
   - Alle SHA-256-Summen stimmen exakt.
   - Kein aktiver Zug nutzt `et_423` oder `legacy_s_bahn_423_430`.
   - Alle Bingo-Quoten summieren sich auf `gridSize² - (joker ? 1 : 0)`.
5. Keine ungetrackten Dateien, Secrets oder Änderungen an `generated_images/` aufnehmen.
6. Bei neuen/geänderten `iconKey`s immer Schema (`x-sf-symbol-map`), die Tabelle in [README.md](README.md) **und** `SharedIconResolver` in `ios/Models/SharedResourceLoader.swift` (bzw. künftig den Android-Mapper) aktualisieren.

## 4. Workflows & Zuständigkeiten

Die 7 Standard-Workflows (neuer Zug, neues Foto, `focalPoint`-Anpassung, neues Bingo-Ereignis, Validierung, iOS-Sync, Golden Fixture) stehen in [README.md](README.md).
