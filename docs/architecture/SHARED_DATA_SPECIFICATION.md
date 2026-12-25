# Gemeinsame Daten- & Backup-Spezifikation (`docs/architecture/SHARED_DATA_SPECIFICATION.md`)

> **Status:** **Implementiert auf Branch `feature/shared-catalog` (Phase B, noch nicht auf `main` gemerged).** Alle produktiven Katalog-, Foto-, Bingo-, Gamification- und Design-Token-Daten liegen als Single Source of Truth unter `shared/` und werden deterministisch nach `ios/Assets.xcassets/`, `ATTRIBUTION.md` und `ios/SharedSyncManifest.json` synchronisiert.

---

## 1. Single-Source-of-Truth- & Synchronisationskonzept

- **Umgesetzter Ansatz:** Gemeinsame JSON- und Bilddateien unter `shared/` als einzige Bearbeitungsquelle + deterministisches Sync-/Validierungsskript (`scripts/shared/sync_assets.py` & `scripts/shared/validate_shared.py`, reine Python-3.10+-Standardbibliothek ohne externe Abhängigkeiten) + CI-Drift-Check (`sync_assets.py --check`).
- **Drift-Manifest (`ios/SharedSyncManifest.json`):** Trackt exakt **225 verwaltete Dateien** (1 `ATTRIBUTION.md`, 5 JSON-Datasets × 2 Dateien, 107 `.imageset`s × 2 Dateien) inkl. SHA-256 zur Erkennung manueller Änderungen und Bereinigung verwaister Artefakte.
- **Vorteil:** Beide Apps bleiben **100 % offline** und lassen sich direkt in Xcode/Gradle bauen, ohne dass Entwickler vorab Build-Generatoren ausführen müssen. Git dedupliziert identische Bild-Blobs automatisch.
- **Keine eigene JSON-Regelsprache:** Tabellen und Schwellenwerte liegen in JSON; Ablauflogik bleibt nativ in Swift & Kotlin und wird über Golden Test Fixtures abgesichert.

---

## 2. Implementierte Datenformate unter `shared/`

| Datei | Inhalt |
| --- | --- |
| `shared/catalog/trains.json` | `schemaVersion`, `catalogVersion`, `legacy423430CatalogID`, `legacyPlaceholder`, `legacySeriesCodeToCatalogID` (33 v2.0-Codes), **50 aktive Baureihen** (inkl. `displayTitle`, `propulsion`, `isDieselMultipleUnit`, `manufacturer`, `builtFromYear`, `regions`, `operators`, `searchKeywords`, `galleryAssetNames`, `spotterFeatures` mit semantischen `iconKey`s). |
| `shared/catalog/photos.json` | **107 Fotometadaten** inkl. `assetName`, `filename`, `attributionSection`, `isLegacyAsset` (nur `et_423`: `true`), `label`, `characteristicDescription`, `photographer`, `license`, `licenseUrl`, `commonsUrl`, **`focalPoint { x, y }`** (34 kuratierte Overrides, Default `0.5, 0.5`), `allowedLicenses` (11 Lizenzen) und `sha256`. |
| `shared/bingo/incidents.json` | **240 Ereignisse** (`everyday`: 80, `common`: 85, `uncommon`: 55, `rare`: 20 mit HTTPS-`source`), 8 Themenkategorien, 21 `exclusivityGroup`s, semantisches `iconKey` + `legacySfSymbol` für Backup-v2-Interop. |
| `shared/rules/gamification.json` | `pendingIdentificationPoints` (0), `firstCatchMultiplier` (2), `uniqueTzBonusPoints` (25), `legacyUnlinkedFallbackPoints` (50), Seltenheitspunkte, 5 Ränge, `levelStepXP` (1000), Bingo-Quoten/XP/Bonus (150), `recentBoardsHistoryCount` (3), Definitionen aller **14 Achievements**. |
| `shared/design/tokens.json` | Signalrot (`#EC0016`), adaptive WCAG-AA Light/Dark-Farben, solide Farben, Gradients, Bingo-Seltenheitsfarben, Spacing, Radien, Shadow und Motion-Tokens. |
| `shared/schemas/*.schema.json` | JSON Schema Draft 2020-12: `train`, `photo`, `bingo`, `gamification`, `tokens` (inkl. `x-sf-symbol-map`) sowie `shared/schemas/backup-v2.schema.json`. |
| `shared/assets/trains/*.jpg` | 107 byte-identische JPEG-Dateien (Quelle für iOS `Assets.xcassets`, künftig Android `assets/` und `ATTRIBUTION.md`). |

### Semantisches Icon-Mapping (`x-sf-symbol-map` & `SharedIconResolver`)
- **Bingo (`shared/schemas/bingo.schema.json`, 8 Icons, bijektiv):** `observation` (`binoculars`), `time` (`clock`), `bistro` (`cup.and.saucer`), `tech` (`gearshape`), `passengers` (`person.2`), `announcement` (`speaker.wave.2`), `luggage` (`suitcase`), `train` (`tram`).
- **Spotter-Guide (`shared/schemas/train.schema.json`, 75 eindeutige `iconKey`s):** Statt einer starken Konsolidierung (im früheren Entwurf "~18–20" geschätzt) wurden alle **75** eindeutigen Spotter-Icons (73 aktive + 2 Legacy-Platzhalter-Icons) verlustfrei auf plattformneutrale `iconKey`s abgebildet. Unbekannte Keys fallen in `SharedIconResolver` sicher auf `tram.fill` zurück.
- **Gamification (`shared/schemas/gamification.schema.json`, 17 `iconKey`s):** 5 Ränge + 14 Achievements (2 überlappende Icons).
- **Vollständige Tabellen:** Siehe [shared/README.md](../../shared/README.md).

### Katalog- & Legacy-Invarianten
- Bestehende 50 `catalogID`s bleiben dauerhaft stabil; Fahrzeugfamilien (`BR 412`, `XXL`, `K7`, `Tz 9457`, `Tz 9015`) werden **ausschließlich** über `catalogID` unterschieden.
- `legacy_s_bahn_423_430` ist kein aktiver Katalogeintrag (zählt nicht zur Gesamtzahl 50).
- `coradia_ilint` = `BR 554` (Wasserstoff, `isDieselMultipleUnit: false`).
- `advanced_trainlab` = `BR 605` (Sonder-/Testzug, `isDieselMultipleUnit: false`).

---

## 3. Automatische Validierungen & Sync (`scripts/shared/`)

Beide Werkzeuge nutzen **ausschließlich die Python-3.10+-Standardbibliothek** (keine externen Abhängigkeiten, kein Netzwerkzugriff):

- **`scripts/shared/validate_shared.py`:**
  - JSON-Schema-Konformität (Draft 2020-12-Subset inkl. `$defs`/`$ref`, `oneOf`, `const`, strikter `bool`-vs.-`int`/`number`-Trennung, Formate `uuid`, `date-time`, `uri`).
  - Eindeutige `id`s, `assetName`s und gültige Referenzen (keine fehlenden oder ungenutzten Bilder, keine Legacy-ID in `trains[]`, kein `et_423` in aktiven Zügen).
  - JPEG-Integrität (Magic-Header `FF D8 FF`, Mindestgröße 1024 Bytes) und exakte SHA-256-Übereinstimmung.
  - Vollständige Lizenzangaben gegen `allowedLicenses` (11 Lizenzen) und Ausschluss nicht erlaubter Lizenzen (`NC`, `ND`, `non-commercial`, `noderiv`).
  - Bingo-Integrität (240 Einträge, Quoten `[80, 85, 55, 20]`, 8 Themen ≥ 20, 20 `rare`-Quellen mit HTTPS, bijektive `iconKey`-Map).
  - Gültige `focalPoint`-Werte (`0.0 <= x, y <= 1.0`), gültige `legacySeriesCodeToCatalogID`-Ziele sowie Validierung der Fixtures unter `shared/fixtures/`.
- **`scripts/shared/sync_assets.py` (inkl. `--check`):**
  - Synchronisiert deterministisch die 5 Datasets und 107 `.imageset`s nach `ios/Assets.xcassets/`.
  - Generiert **`ATTRIBUTION.md`** direkt aus `shared/catalog/photos.json` (kein separates `generate_attribution.py`-Skript erforderlich) inkl. Auto-Generated-Kommentar.
  - Pflegt **`ios/SharedSyncManifest.json`** (225 verwaltete Dateien) und bereinigt verwaiste Sync-Artefakte (geschützte Pfade wie `AppIcon.appiconset/` und `AccentColor.colorset/` werden niemals angetastet).
- **`scripts/shared/test_shared_tooling.py --require-shared`:** 36 Unit- und isolierte Negativ-/Integrationstests.

---

## 4. Plattformübergreifendes Backup-Schema v2 (`shared/schemas/backup-v2.schema.json`)

Eine neue Schema-Version v3 ist aktuell **nicht** erforderlich — das bestehende Format v2 ist bereits plattformneutral.

### Exportiert vs. lokal (verbindliche Abgrenzung)

| Datenart | Im Backup v2? | Hinweis |
| --- | --- | --- |
| Sichtungen (`id`, `spottedAt`, `tzNumber`, `latitude`, `longitude`, `stationOrLocationName`, `notes`) | Ja | ISO-8601 |
| Zuordnung (`trainCatalogID`, `trainSeriesCode`, `isPendingIdentification`) | Ja | `catalogID` primär, `seriesCode` Fallback für v1 |
| Persönliche Fotos (`photoBase64`) | Ja | Optionales JPEG Base64; leerer String → `null` |
| Persönliche Titelbilder (`customCovers[]`) | Ja | Referenz auf `trainCatalogID` + `spottingID` |
| Archivierte DB-Bingo-Fahrten (`bingoGames[]` inkl. Zellen) | Ja | Nur `isArchived == true` |
| Laufende (unarchivierte) Bingo-Partie | **Nein** | Nur lokal |
| `BingoCell.didCelebrateRare` | **Nein** | Nur lokales UI-Flag |
| Einstellungen (`gridSize`, `difficultyMode`, `recentBoards`) | **Nein** | Nur lokal (`UserDefaults` / `DataStore`) |
| Interne `TrainModel.id`-UUIDs | **Nein** | Auflösung über `catalogID` |

### Interoperabilitätsregeln
- **UUIDs:** Case-insensitive vergleichen.
- **Zeitstempel:** ISO-8601 (UTC `Z`, beim Lesen auch Sekundenbruchteile & Offsets akzeptieren).
- **Fehlende/optionale Werte:** `customCovers` optional; bei `schemaVersion == 1` ohne Zug = `isPendingIdentification: false` (50 XP), bei `schemaVersion == 2` = `dto.isPendingIdentification ?? true`.
- **Fotos:** Leeres/whitespace `photoBase64` → `null`; ungültiges Base64 → vollständiger Import-Rollback.
- **GPS:** Nur übernehmen, wenn beide Werte endlich sind (`lat ∈ [-90, 90]`, `lon ∈ [-180, 180]`).
- **Bingo-`iconName`:** Android mappt die 8 SF-Symbol-Namen (plus `star.fill` für das 5×5-Joker-Feld) beim Import auf `iconKey` und exportiert dieselben Namen, damit iOS 2.1 unverändert Android-Backups importieren kann.
- **`customCovers`:** Niemals leeres `legacy_s_bahn_423_430` für ungültige Cover-Referenzen anlegen.
- **Duplikate & Atomarität:** Bereits vorhandene IDs (auch innerhalb derselben Datei) werden übersprungen; Import erfolgt transaktional (iOS: isolierter `ModelContext`; Android: `withTransaction` + Streaming + Aufräumen temporärer Dateien bei Fehler).

### Backup-Testmatrix
`iOS → Android`, `Android → iOS`, `iOS → Android → iOS`, `Android → iOS → Android`, `v1 → Android` sowie korrupte/unvollständige Dateien (0 Änderungen am Bestand).

---

## 5. Golden Test Fixtures (`shared/fixtures/`)

| # | Datei / Szenario | Erwartetes Ergebnis (iOS == Android) |
| --- | --- | --- |
| G01 | `gamification/g01_first_catch_tz_bonus.json` — Erstfund + neuer Tz-Bonus (`ice_3neo`, `"tz 8012"`) | `1025 XP`, `isFirstCatch=true`, `isNewTzUnit=true` |
| G02 | `gamification/g02_repeat_and_tz_normalization.json` — Zweitsichtung & normalisierte Tz-Duplikate (`ice_4`: `"tz 9001"`, `"9001"`, `"TZ. 9002"`) | `225`, `100`, `125` XP; Summe `450`, `uniqueTzCount=2` |
| G03 | `gamification/g03_same_timestamp_tiebreak.json` — Zeitgleicher Timestamp-Tiebreak | Sortierung nach `spottedAt`, dann **UUID case-insensitive** (Swift `UUID.uuidString` ist Großbuchstaben, Android `UUID.toString()` Kleinbuchstaben; gemischte Eingaben wie `...000F` vs. `...000a` müssen vor dem Vergleich normalisiert werden) |
| G04 | `gamification/g04_unidentified_zero_xp.json` — Neue unbestimmte Sichtung (`isPendingIdentification=true`) | `0 XP`, zählt nicht in Gesamt-Sichtungen/Achievements |
| G05 | `gamification/g05_delayed_identification.json` — Nachträgliche Identifizierung | Metadaten (Datum, GPS, Ort, Notiz, Foto) bleiben erhalten, reguläre XP |
| G06 | `gamification/g06_unassign_spotting.json` — Unassign einer identifizierten Sichtung | `isPendingIdentification=true`, `0 XP`, Cover entfernt |
| G07 | `gamification/g07_legacy_v20_orphan.json` — v2.0-Altbestand-Waise (`trainModel=nil, isPendingIdentification=false`) | `isLegacyUnlinked=true`, `50 XP` (bleibt nach Bearbeitung) |
| G08 | `catalog/g08_legacy_423_430_migration.json` — Schrittweise Klärung von 2× `BR 423 / 430` | Legacy bleibt nach 1. Klärung, gelöscht nach 2.; `regio_commuter` erhalten; **XP-Verhalten v2.1:** Durch unabhängigen 2×-Erstfund je `TrainModel` steigt die Summe von `300 XP` (`200+100`) auf `400 XP` (`br423[s1]: 200 + legacy[s2]: 200`) und bleibt nach Umzug von `s2` nach `br430` bei `400 XP` (im Gegensatz zum 1-Sichtungs-Upgrade `200 → 200 XP`) |
| G09 | `gamification/g09_br605_dmu_classification.json` — `BR 605` (`advanced_trainlab`) | Zählt nicht als Dieseltriebwagen (`auf_dem_land`) |
| G10 | `gamification/g10_achievements_and_ranks.json` — Alle 14 Achievements & Rang-Grenzen | Exakte Schwellen 0/500/1500/3000/6000, Level `max(1, score/1000 + 1)` |
| G11 | `search/g11_tokenized_search.json` — Tokenisierte AND-Suche (Umlaute/Diakritika) | Case- & diakritik-insensitive Suche (`de_DE`) über den kombinierten Suchtext (z. B. `"Trans Regio"` findet `desiro_ml_460` sowie weitere Züge, deren Text beide Tokens enthält, z. B. `talent_2`, `twindexx_regio`, `dosto_br146`) |
| G12 | `backups/g12_*.json` — Backup-Roundtrip & Fehler-Rollback | 5 Dateien (`v1_backup_sample`, `v2_backup_roundtrip`, `dangling_cover_and_duplicates`, `corrupt_base64_rollback`, `expected`); identische Summaries, 0 Orphan-Legacy, atomarer Rollback |

**Bingo-Invarianten (`shared/fixtures/bingo/bingo_invariants.json`, analog `bingo-check`):** Für `size ∈ {3, 4, 5} × chaos ∈ {false, true}` je 1.000 Bretter & Feldtausche: korrekte Größe/Joker (Index 12 bei 5×5), eindeutige IDs/Texte, ≥ `size + 1` Kategorien, keine doppelte `exclusivityGroup`, exakte Quoten, mindestens eine komplette leichte Linie, Berücksichtigung der letzten 3 Bretter und Invariantenerhalt beim Feldtausch.
