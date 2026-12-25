# AGENTS.md – `shared/` (Single Source of Truth)

Diese Anleitung ergänzt die Root-[AGENTS.md](../AGENTS.md) für alle Änderungen an gemeinsamen Daten, Assets, Regeln, Design-Tokens und JSON-Schemas unter `shared/`.

## 1. Verbindliche Rolle

- `shared/` ist ab **Phase B** die einzige verbindliche Quelle (*Single Source of Truth*) für alle plattformunabhängigen Inhalte von **TrainSammler** (iOS & Android).
- Plattformspezifische Dateien (z. B. `ios/Models/TrainCatalogMetadata.swift`, `ios/Assets.xcassets/BingoCatalog.dataset/incidents.json`) werden über Sync-Skripte gespeist und nicht unabhängig gepflegt.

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

1. Alle JSON-Dateien syntaktisch und gegen ihre JSON-Schemas (Draft 2020-12) validieren.
2. Referentielle Integrität prüfen:
   - Jeder `assetName` und jeder Eintrag in `galleryAssetNames` existiert in `photos.json` und als `.jpg` unter `assets/trains/`.
   - Alle SHA-256-Summen stimmen exakt.
   - Kein aktiver Zug nutzt `et_423` oder `legacy_s_bahn_423_430`.
   - Alle Bingo-Quoten summieren sich auf `gridSize² - (joker ? 1 : 0)`.
3. Keine ungetrackten Dateien, Secrets oder Änderungen an `generated_images/` aufnehmen.
4. Bei neuen/geänderten `iconKey`s immer Schema (`x-sf-symbol-map`) **und** die Tabelle in [README.md](README.md) aktualisieren.

## 4. Workflows & Zuständigkeiten

Die 7 Standard-Workflows (neuer Zug, neues Foto, `focalPoint`-Anpassung, neues Bingo-Ereignis, Validierung, iOS-Sync, Golden Fixture) stehen in [README.md](README.md).
