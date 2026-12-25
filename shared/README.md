# Shared (`shared/`)

> **Status: Phase B (`feature/shared-catalog`) — Single Source of Truth aktiv.**

Dieses Verzeichnis enthält die einzige verbindliche Quelle (*Single Source of Truth*) für alle plattformunabhängigen Produktinhalte von **TrainSammler** (iOS & Android).

## Struktur

```text
shared/
├── AGENTS.md                        # Verbindliche Regeln & Grenzen für Änderungen unter shared/
├── README.md                        # Übersicht, Workflows & kanonische Icon-Tabellen
├── assets/trains/*.jpg              # 107 byte-identische JPEG-Quelldateien (inkl. Legacy et_423.jpg)
├── catalog/
│   ├── trains.json                  # 50 aktive Baureihen + legacyPlaceholder + 33 Legacy-Mappings
│   └── photos.json                  # 107 Fotometadaten, 34 focalPoint-Overrides, 11 Lizenzen, SHA-256
├── bingo/
│   └── incidents.json               # 240 DB-Bingo-Ereignisse (ICE_IC_ONLY) mit iconKey & legacySfSymbol
├── rules/
│   └── gamification.json            # XP-Regeln, 5 Ränge, Bingo-Quoten, 14 Achievements
├── design/
│   └── tokens.json                  # Farben (Light/Dark, Hex & RGBA), Gradients, Spacing, Radius, Shadow, Motion
├── schemas/
│   ├── train.schema.json            # JSON Schema Draft 2020-12 (+ x-sf-symbol-map)
│   ├── photo.schema.json            # JSON Schema Draft 2020-12
│   ├── bingo.schema.json            # JSON Schema Draft 2020-12 (+ x-sf-symbol-map)
│   ├── gamification.schema.json     # JSON Schema Draft 2020-12 (+ x-sf-symbol-map)
│   ├── tokens.schema.json           # JSON Schema Draft 2020-12
│   └── backup-v2.schema.json        # JSON Schema Draft 2020-12 (Backup v2 + v1-Import-Regeln)
└── fixtures/                        # Golden Test Fixtures (G01–G12 & bingo/bingo_invariants.json)
```

## Bestandsübersicht (v2.1)

| Bereich | Anzahl | Quelle / Besonderheit |
| :--- | ---: | :--- |
| Aktive Züge (`catalog/trains.json`) | 50 | 6 `special`, 19 `high_speed`, 18 `regional`, 7 `s_bahn` |
| Legacy-Altbestand-Platzhalter | 1 | `legacy_s_bahn_423_430` (nicht in `trains[]`) |
| Legacy-Baureihen-Mappings | 33 | `legacySeriesCodeToCatalogID` |
| Fotos & JPEGs (`catalog/photos.json`, `assets/trains/`) | 107 | Byte-identisch zu `ios/Assets.xcassets/`, inkl. `isLegacyAsset: true` nur für `et_423` |
| `focalPoint`-Overrides | 34 | Übrige 73 nutzen `{"x": 0.5, "y": 0.5}` |
| Zugelassene Fotolizenzen | 11 | Exakte Zuordnung zu `ATTRIBUTION.md` |
| DB-Bingo-Ereignisse (`bingo/incidents.json`) | 240 | 80 `everyday`, 85 `common`, 55 `uncommon`, 20 `rare`; `ICE_IC_ONLY` |
| Ränge (`rules/gamification.json`) | 5 | 0, 500, 1500, 3000, 6000 XP |
| Achievements (`rules/gamification.json`) | 14 | 13 feste Ziele + `nahverkehrsexperte` (`active_regional_count`) |
| Spotter-Feature-Icons (`train.schema.json`) | 75 | 73 aktive + 2 Legacy-Platzhalter-Icons |
| Bingo-Icons (`bingo.schema.json`) | 8 | Bijektiv auf `legacySfSymbol` |
| Gamification-Icons (`gamification.schema.json`) | 17 | 5 Ränge + 14 Achievements (2 überlappend) |

## Entwickler-Workflows

### 1. Neuen Zug hinzufügen
1. Füge zuerst alle zugehörigen Fotos über Workflow 2 hinzu.
2. Ergänze den neuen Eintrag am Ende der passenden Kategorie in `shared/catalog/trains.json` unter `trains[]` mit stabiler, eindeutiger `catalogID` (`^[a-z0-9_]+$`).
3. Verwende ausschließlich existierende `iconKey`s aus `shared/schemas/train.schema.json` (`x-sf-symbol-map`).
4. Bei Bedarf `iconKey`-Mapping zuerst im Schema + in iOS/Android-Mappern erweitern.
5. **Niemals** `legacy_s_bahn_423_430` in `trains[]` aufnehmen oder bestehende `catalogID`s umbenennen.
6. Validiere (`Workflow 5`) und synchronisiere iOS (`Workflow 6`).

### 2. Neues Foto hinzufügen
1. Lege die optimierte JPEG-Datei unter `shared/assets/trains/<assetName>.jpg` ab (keine NC-/ND-Lizenzen, keine KI-Bilder).
2. Berechne die SHA-256-Prüfsumme (64-stelliger Kleinbuchstaben-Hex-String), z. B. `shasum -a 256 shared/assets/trains/<assetName>.jpg`.
3. Ergänze den Eintrag in `shared/catalog/photos.json` in der passenden Sektion (`special`, `high_speed`, `regional`, `s_bahn`) mit `isLegacyAsset: false`, `photographer`, `license` (muss in `allowedLicenses` stehen), exakter `licenseUrl`, `commonsUrl`, `focalPoint` und `sha256`.
4. Verknüpfe `assetName` in `shared/catalog/trains.json` (`assetName` und/oder `galleryAssetNames`).
5. Aktualisiere die generierten iOS-Dateien und `ATTRIBUTION.md` über `python3 scripts/shared/sync_assets.py` (Workflow 6) und validiere anschließend (Workflow 5).

### 3. `focalPoint` eines Fotos anpassen
1. Suche den Eintrag in `shared/catalog/photos.json` anhand von `assetName`.
2. Passe `focalPoint` im Bereich `0.0...1.0` für `x` und `y` an (Standard ist `{"x": 0.5, "y": 0.5}`).
3. Ändere die JPEG-Datei selbst nicht.
4. Validiere (`Workflow 5`) und synchronisiere iOS (`Workflow 6`), damit `TrainImageFraming` aktualisiert wird.

### 4. Neues DB-Bingo-Ereignis hinzufügen
1. Prüfe, dass das Ereignis fachlich ausschließlich für **ICE- und IC-Fahrten** (`ICE_IC_ONLY`) passt.
2. Ergänze den Eintrag in `shared/bingo/incidents.json` unter `incidents[]` mit eindeutiger `id` (`^[a-z0-9-]+$`), `text`, `rule`, `category`, `rarity` (`everyday`|`common`|`uncommon`|`rare`), passendem `iconKey` und dem zugehörigen `legacySfSymbol` aus der Tabelle unten.
3. Optional: `exclusivityGroup` setzen, falls sich zwei Ereignisse auf demselben Brett ausschließen, sowie `source` (`kind`: `"Bericht"`|`"Anekdote"`, `url`: `https://...`).
4. Validiere (`Workflow 5`) und synchronisiere iOS (`Workflow 6`).

### 5. `shared/` validieren
1. Führe `python3 scripts/shared/validate_shared.py` aus (reine Python-3.10+-Standardbibliothek, keine externen Pakete).
2. Prüfe: JSON-Schema-Konformität (Draft 2020-12), Eindeutigkeit aller IDs, Existenz aller referenzierten `assetName`s, exakte SHA-256-Übereinstimmung aller 107+ JPEGs, Lizenz-Whitelist (`allowedLicenses`), keine SF Symbols in `trains.json`, Konsistenz von Bingo-Quoten sowie Fixture-Validierung.
3. Optional für Tooling-Änderungen: `python3 scripts/shared/test_shared_tooling.py --require-shared`.
4. Bei Bedarf iOS-Tests ohne Simulator gemäß `AGENTS.md` ausführen.

### 6. iOS aus `shared/` synchronisieren
1. Führe `python3 scripts/shared/sync_assets.py` aus (schreibt deterministisch die 5 Datasets, 107 `.imageset`s, `ATTRIBUTION.md` und `ios/SharedSyncManifest.json`; 225 verwaltete Dateien).
2. Prüfe Drift read-only mit `python3 scripts/shared/sync_assets.py --check`.
3. Prüfe die erzeugten Diffs in `ios/` (`Assets.xcassets/`, `SharedSyncManifest.json`) und `ATTRIBUTION.md` mit `git diff`.
4. Führe keine manuellen parallelen Edits in generierten Dateien durch.

### 7. Golden Test Fixture hinzufügen
1. Lege neue plattformübergreifende Referenzdateien unter `shared/fixtures/` ab (z. B. `backups/`, `bingo/`, `catalog/`, `gamification/`, `search/`).
2. Verwende ausschließlich synthetische Testdaten — niemals echte Nutzerfotos, UUIDs oder Standortdaten.
3. Führe `python3 scripts/shared/validate_shared.py` aus und stelle sicher, dass beide Plattform-Testsuiten (iOS XCTest & künftig Android JUnit) dieselbe Fixture-Datei konsumieren.

## Kanonische `iconKey` → SF-Symbol-Tabellen

Diese Tabellen entsprechen exakt den `x-sf-symbol-map`-Objekten in den jeweiligen JSON-Schemas.

### Zug- & Spotter-Guide-Icons (`shared/schemas/train.schema.json`, 75 Einträge)

| `iconKey` | SF Symbol |
| :--- | :--- |
| `aero_wind` | `wind` |
| `align_bottom` | `arrow.down.to.line` |
| `battery_block` | `bolt.batteryblock.fill` |
| `battery_full` | `battery.100.bolt` |
| `bed_double` | `bed.double.fill` |
| `bogie_pair_outline` | `circle.grid.2x1` |
| `bogie_pair_solid` | `circle.grid.2x1.fill` |
| `cab_window` | `window.ceiling` |
| `carriage_side` | `car.side.fill` |
| `check_verified` | `checkmark.circle.fill` |
| `circle_solid` | `circle.fill` |
| `color_palette` | `paintpalette.fill` |
| `couple_direction` | `arrow.triangle.pull` |
| `coupler_link` | `link` |
| `crown` | `crown.fill` |
| `diamond_solid` | `diamond.fill` |
| `diesel_engine` | `engine.combustion` |
| `door_open` | `door.left.hand.open` |
| `door_sliding_open` | `door.sliding.left.hand.open` |
| `door_split_double` | `rectangle.portrait.split.2x1` |
| `double_deck` | `arrow.up.and.down` |
| `electric_bolt` | `bolt.fill` |
| `electric_dual_system` | `bolt.badge.a.fill` |
| `end_to_end` | `arrow.forward.to.line` |
| `eye_view` | `eye.fill` |
| `face_smile` | `face.smiling` |
| `face_smile_filled` | `face.smiling.inverse` |
| `fast_accel` | `hare.fill` |
| `flag` | `flag.fill` |
| `flags_crossed` | `flag.2.crossed` |
| `front_grid` | `square.grid.2x2` |
| `gap_bridge` | `rectangle.compress.vertical` |
| `gears_testing` | `gearshape.2.fill` |
| `headlight_bulb` | `lightbulb.fill` |
| `headlight_led` | `lightbulb.led.fill` |
| `heritage_cycle` | `clock.arrow.circlepath` |
| `hybrid_deck` | `arrow.up.arrow.down.square` |
| `hydrogen_drop` | `drop.fill` |
| `leaf_efficiency` | `leaf.fill` |
| `led_strip` | `light.strip.2` |
| `length_measure_outline` | `ruler` |
| `length_measure_solid` | `ruler.fill` |
| `locomotive_box` | `cube.fill` |
| `locomotive_tunnel` | `tram.tunnel.fill` |
| `louvers_horizontal` | `line.3.horizontal` |
| `music_note` | `music.note` |
| `name_tag` | `tag.fill` |
| `network_multi_system` | `network` |
| `night_stars` | `moon.stars.fill` |
| `number_hash` | `number` |
| `oval_nose` | `oval.fill` |
| `paintbrush` | `paintbrush.fill` |
| `panorama_zoom` | `arrow.up.left.and.down.right.magnifyingglass` |
| `people_group` | `person.3.fill` |
| `people_two` | `person.2.fill` |
| `radio_waves` | `antenna.radiowaves.left.and.right` |
| `raised_roof` | `building.2.crop.none` |
| `roof_mounted` | `arrow.up.to.line` |
| `sensor_waveform` | `waveform.path.ecg` |
| `shield_half` | `shield.lefthalf.filled` |
| `sound_wave` | `speaker.wave.3.fill` |
| `sparkles` | `sparkles` |
| `speedometer` | `speedometer` |
| `split_wing_train` | `scissors` |
| `square_solid` | `square.fill` |
| `swiss_cross_square` | `plus.square.fill` |
| `third_rail_power` | `bolt.horizontal.fill` |
| `tilt_horizontal` | `arrow.left.and.right` |
| `train_solid` | `tram.fill` |
| `trapezoid_windows` | `rectangle.on.rectangle.angled` |
| `walk_boarding` | `figure.walk` |
| `warning` | `exclamationmark.triangle.fill` |
| `wheelchair_accessible` | `figure.roll` |
| `window_laser` | `window.shade.closed` |
| `windshield_curved` | `windshield.front.and.heat.waves` |

### DB-Bingo-Icons (`shared/schemas/bingo.schema.json`, 8 Einträge, bijektiv)

| `iconKey` | `legacySfSymbol` |
| :--- | :--- |
| `announcement` | `speaker.wave.2` |
| `bistro` | `cup.and.saucer` |
| `luggage` | `suitcase` |
| `observation` | `binoculars` |
| `passengers` | `person.2` |
| `tech` | `gearshape` |
| `time` | `clock` |
| `train` | `tram` |

### Gamification-Icons (`shared/schemas/gamification.schema.json`, 17 Einträge)

| `iconKey` | SF Symbol |
| :--- | :--- |
| `battery_block` | `bolt.batteryblock.fill` |
| `binoculars` | `binoculars.fill` |
| `camera_aperture` | `camera.aperture` |
| `crown` | `crown.fill` |
| `electric_circle` | `bolt.horizontal.circle.fill` |
| `fuel_pump` | `fuelpump.fill` |
| `location_pin` | `mappin.and.ellipse` |
| `map` | `map.fill` |
| `number_badge` | `number.square.fill` |
| `s_bahn_circle` | `s.circle.fill` |
| `star_circle` | `star.circle.fill` |
| `ticket` | `ticket.fill` |
| `train_circle` | `tram.circle.fill` |
| `train_solid` | `tram.fill` |
| `trophy` | `trophy.fill` |
| `verified_seal` | `checkmark.seal.fill` |
| `walk_boarding` | `figure.walk` |

## Weiterführende Dokumentation

- Verbindliche Regeln für `shared/`: [AGENTS.md](AGENTS.md)
- Monorepo-Anleitung: [../AGENTS.md](../AGENTS.md)
- Daten- & Backup-Spezifikation: [../docs/architecture/SHARED_DATA_SPECIFICATION.md](../docs/architecture/SHARED_DATA_SPECIFICATION.md)
- Bildnachweise: [../ATTRIBUTION.md](../ATTRIBUTION.md)
