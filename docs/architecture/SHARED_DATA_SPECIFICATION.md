# Gemeinsame Daten- & Backup-Spezifikation (`docs/architecture/SHARED_DATA_SPECIFICATION.md`)

> **Status:** Zielspezifikation für **Phase B** (`feature/shared-catalog`). In Phase A liegen die produktiven Katalogdaten weiterhin unverändert unter `ios/Models/TrainCatalogMetadata.swift` und `ios/Assets.xcassets/`.

---

## 1. Single-Source-of-Truth- & Synchronisationskonzept

- **Empfohlener Ansatz:** Gemeinsame JSON- und Bilddateien unter `shared/` als einzige Bearbeitungsquelle + deterministisches Sync-/Validierungsskript (`scripts/shared/sync_assets.py` & `scripts/shared/validate_shared.py`) + CI-Drift-Check (`sync_assets.py --check`).
- **Vorteil:** Beide Apps bleiben **100 % offline** und lassen sich direkt in Xcode/Gradle bauen, ohne dass Entwickler vorab Build-Generatoren ausführen müssen. Git dedupliziert identische Bild-Blobs automatisch.
- **Keine eigene JSON-Regelsprache:** Tabellen und Schwellenwerte liegen in JSON; Ablauflogik bleibt nativ in Swift & Kotlin und wird über Golden Test Fixtures abgesichert.

---

## 2. Geplante Datenformate unter `shared/`

| Datei | Inhalt |
| --- | --- |
| `shared/catalog/trains.json` | `schemaVersion`, `legacy423430CatalogID`, `legacyPlaceholder`, `legacySeriesCodeToCatalogID` (33 v2.0-Codes), **50 aktive Baureihen** (inkl. `displayTitle`, `propulsion`, `isDieselMultipleUnit`, `manufacturer`, `builtFromYear`, `regions`, `operators`, `searchKeywords`, `galleryAssetNames`, `spotterFeatures` mit semantischen `iconKey`s). |
| `shared/catalog/photos.json` | **107 Fotometadaten** inkl. `assetName`, `filename`, `label`, `characteristicDescription`, `photographer`, `license`, `licenseUrl`, `commonsUrl`, **`focalPoint { x, y }`** (aus den 34 kuratierten Einträgen in `TrainImageView.swift`, Default `0.5, 0.5`) und `sha256`. |
| `shared/bingo/incidents.json` | **240 Ereignisse** (`everyday`: 80, `common`: 85, `uncommon`: 55, `rare`: 20 mit HTTPS-`source`), 8 Themenkategorien, 21 `exclusivityGroup`s, semantisches `iconKey` + `legacySfSymbol` für Backup-v2-Interop. |
| `shared/rules/gamification.json` | `uniqueTzBonusPoints` (25), `legacyUnlinkedFallbackPoints` (50), Seltenheitspunkte, 5 Ränge, `levelStepXP` (1000), Bingo-Quoten/XP/Bonus (150), `recentBoardsHistoryCount` (3), Definitionen aller **14 Achievements**. |
| `shared/design/tokens.json` | Signalrot (`#EC0016`), adaptive WCAG-AA Light/Dark-Farben, Status-/Seltenheitsfarben, Radien, Abstände. |
| `shared/schemas/*.schema.json` | JSON-Schemas (inkl. `backup-v2.schema.json`). |
| `shared/assets/trains/*.jpg` | 107 optimierte JPEG-Dateien (Quelle für iOS `Assets.xcassets`, Android `assets/` und `ATTRIBUTION.md`). |

### Semantisches Icon-Mapping
- **Bingo (8 Icons):** `observation` (`binoculars`), `time` (`clock`), `bistro` (`cup.and.saucer`), `tech` (`gearshape`), `passengers` (`person.2`), `announcement` (`speaker.wave.2`), `luggage` (`suitcase`), `train` (`tram`).
- **Spotter-Guide:** Die derzeit 73 verschiedenen SF-Symbol-Strings werden in Phase B auf ca. 18–20 semantische `iconKey`s konsolidiert (`train_front`, `door`, `window`, `pantograph`, `battery`, `hydrogen`, `diesel`, `electric`, `speed`, `length`, `color_livery`, `lighting`, `accessibility`, `interior`, `coupling`, `badge`, `number`, `signal`, `roof`, `sound`). Unbekannte Keys fallen sicher auf ein Standard-Icon zurück.

### Katalog- & Legacy-Invarianten
- Bestehende 50 `catalogID`s bleiben dauerhaft stabil; Fahrzeugfamilien (`BR 412`, `XXL`, `K7`, `Tz 9457`, `Tz 9015`) werden **ausschließlich** über `catalogID` unterschieden.
- `legacy_s_bahn_423_430` ist kein aktiver Katalogeintrag (zählt nicht zur Gesamtzahl 50).
- `coradia_ilint` = `BR 554` (Wasserstoff, `isDieselMultipleUnit: false`).
- `advanced_trainlab` = `BR 605` (Sonder-/Testzug, `isDieselMultipleUnit: false`).

---

## 3. Automatische Validierungen (`scripts/shared/validate_shared.py`, geplant)

- JSON-Schema-Konformität aller Dateien.
- Eindeutige `id`s, `assetName`s und gültige Referenzen (keine fehlenden oder ungenutzten Bilder).
- JPEG-Integrität (Magic-Header, Dateigrößen-Plausibilität).
- Vollständige Lizenzangaben und Ausschluss nicht erlaubter Lizenzen (`NC`, `ND`, `non-commercial`, `noderiv`).
- Drift-Check für `ATTRIBUTION.md` und synchronisierte App-Assets.
- Bingo-Integrität (240 Einträge, Quoten `[80, 85, 55, 20]`, 8 Themen ≥ 20, 20 `rare`-Quellen mit HTTPS).
- Gültige `focalPoint`-Werte (`0.0 <= x, y <= 1.0`) und gültige `legacySeriesCodeToCatalogID`-Ziele.

---

## 4. Plattformübergreifendes Backup-Schema v2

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
- **Bingo-`iconName`:** Android mappt die 8 SF-Symbol-Namen beim Import auf `iconKey` und exportiert dieselben 8 SF-Symbol-Namen, damit iOS 2.1 unverändert Android-Backups importieren kann.
- **`customCovers`:** Niemals leeres `legacy_s_bahn_423_430` für ungültige Cover-Referenzen anlegen.
- **Duplikate & Atomarität:** Bereits vorhandene IDs (auch innerhalb derselben Datei) werden übersprungen; Import erfolgt transaktional (iOS: isolierter `ModelContext`; Android: `withTransaction` + Streaming + Aufräumen temporärer Dateien bei Fehler).

### Backup-Testmatrix
`iOS → Android`, `Android → iOS`, `iOS → Android → iOS`, `Android → iOS → Android`, `v1 → Android` sowie korrupte/unvollständige Dateien (0 Änderungen am Bestand).

---

## 5. Golden Test Fixtures (`shared/fixtures/`, geplant)

| # | Szenario | Erwartetes Ergebnis (iOS == Android) |
| --- | --- | --- |
| G01 | Erstfund + neuer Tz-Bonus (`ice_3neo`, `"tz 8012"`) | `1025 XP`, `isFirstCatch=true`, `isNewTzUnit=true` |
| G02 | Zweitsichtung & normalisierte Tz-Duplikate (`ice_4`: `"tz 9001"`, `"9001"`, `"TZ. 9002"`) | `225`, `100`, `125` XP; Summe `450`, `uniqueTzCount=2` |
| G03 | Zeitgleicher Timestamp-Tiebreak | Deterministische Sortierung nach UUID (case-insensitive) |
| G04 | Neue unbestimmte Sichtung (`isPendingIdentification=true`) | `0 XP`, zählt nicht in Gesamt-Sichtungen/Achievements |
| G05 | Nachträgliche Identifizierung | Metadaten (Datum, GPS, Ort, Notiz, Foto) bleiben erhalten, reguläre XP |
| G06 | Unassign einer identifizierten Sichtung | `isPendingIdentification=true`, `0 XP`, Cover entfernt |
| G07 | v2.0-Altbestand-Waise (`trainModel=nil, isPendingIdentification=false`) | `isLegacyUnlinked=true`, `50 XP` (bleibt nach Bearbeitung) |
| G08 | Schrittweise Klärung von 2× `BR 423 / 430` | Legacy bleibt nach 1. Klärung, gelöscht nach 2.; `regio_commuter` erhalten |
| G09 | `BR 605` (`advanced_trainlab`) | Zählt nicht als Dieseltriebwagen (`auf_dem_land`) |
| G10 | Alle 14 Achievements & Rang-Grenzen | Exakte Schwellen 0/500/1500/3000/6000, Level `max(1, score/1000 + 1)` |
| G11 | Tokenisierte AND-Suche (Umlaute/Diakritika) | Case- & diakritik-insensitive Suche (`de_DE`) |
| G12 | Backup-Roundtrip & Fehler-Rollback | Identische Summaries, 0 Orphan-Legacy, atomarer Rollback |

**Bingo-Invarianten (analog `bingo-check`):** Für `size ∈ {3, 4, 5} × chaos ∈ {false, true}` je 1.000 Bretter & Feldtausche: korrekte Größe/Joker (Index 12 bei 5×5), eindeutige IDs/Texte, ≥ `size + 1` Kategorien, keine doppelte `exclusivityGroup`, exakte Quoten, mindestens eine komplette leichte Linie, Berücksichtigung der letzten 3 Bretter und Invariantenerhalt beim Feldtausch.
