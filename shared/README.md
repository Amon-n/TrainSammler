# Shared (`shared/`)

> **Status: Geplant für Phase B — noch nicht befüllt.**

Dieses Verzeichnis wird in **Phase B** (`feature/shared-catalog`) zur einzigen verbindlichen Quelle (*Single Source of Truth*) für alle plattformunabhängigen Produktinhalte von **TrainSammler (iOS & Android)**.

## Geplante Inhalte (Phase B)

- `catalog/` — `trains.json` (50 aktive Baureihen + Legacy-Mappings) und `photos.json` (107 Fotometadaten inkl. `focalPoint` und Lizenzen)
- `bingo/` — `incidents.json` (240 Bingo-Ereignisse mit semantischen `iconKey`s)
- `assets/trains/` — 107 optimierte JPEG-Quelldateien
- `design/` — `tokens.json` (WCAG-AA-Farben, Radien, Abstände)
- `rules/` — `gamification.json` (XP-Tabellen, Ränge, 14 Achievements, Bingo-Quoten)
- `schemas/` — JSON-Schemas inkl. `backup-v2.schema.json`
- `fixtures/` — Gemeinsame Golden Test Fixtures und Backup-Referenzdateien

In der aktuellen **Phase A** liegen die produktiven iOS-Daten unverändert unter `ios/Models/TrainCatalogMetadata.swift` und `ios/Assets.xcassets/`.

Details siehe [docs/architecture/SHARED_DATA_SPECIFICATION.md](../docs/architecture/SHARED_DATA_SPECIFICATION.md).
