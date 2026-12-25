# Designsystem & Feature-Paritätsmatrix (`docs/design/FEATURE_PARITY.md`)

**Ziel:** Identische Markenidentität und vollständiger Funktionsumfang auf **iOS** (implementiert, Version 2.1) und **Android** (geplant, Startversion `2.1.0`) bei **plattformgerechter nativer Bedienung**.

---

## 1. Gemeinsame Designsprache

Die verbindlichen Tokens werden in Phase B aus `ios/Views/DesignSystem/AppTheme.swift` nach `shared/design/tokens.json` überführt:

- **Signalrot:** Emblem/Share `#EC0016`, Fläche `#D90015` (Light) / `#DF0F22` (Dark), Text/Icons `#C80013` (Light) / `#FF5A67` (Dark) — WCAG-AA ≥ 5,0:1.
- **Oberflächen:** Ruhiges Collector-Design — Light Canvas `#F6F6F8` / Surface `#FFFFFF`, Dark Canvas `#0B0B0E` / Surface `#18181D`.
- **Typografie:** System-Sans (SF / Roboto) + **Monospace** mit Tabular Figures für Baureihen (`BR 408`), Tz-Nummern und Kennwerte.
- **Sammelkarten:** Fotografisch, kuratierter `focalPoint` aus `photos.json`, Scrim für Lesbarkeit, **Schwarz-Weiß** (volle Deckkraft, ohne `?`-Overlay) für unentdeckte Züge, dezenter metallischer **Gold-Verlauf** für legendäre Karten.
- **Fortschritt & Logbuch:** Streckenförmiger Fortschritt (`RailwayProgressTrack`), Fahrkartenästhetik (seitliche Einkerbungen + Perforationslinie), ruhiges DB-Bingo.
- **Light & Dark Mode:** Adaptiv nach Systemeinstellung.

---

## 2. Screen-für-Screen Paritätsmatrix

| Tab / Ansicht | iOS (`ios/Views/`) | Android (geplant, Compose) | Gemeinsame Kernfunktionen | Native Anpassung |
| --- | --- | --- | --- | --- |
| Tab 1: **Spotten** | `QuickSpotView` | `QuickSpotScreen` | Standort-Pill (GPS/Manuell/Veraltet/Deaktiviert), Foto-Kachel (auch ohne Baureihe), Mediathek, Schnellauswahl, 50-Baureihen-Picker, Tz/Notiz, Toast | Snackbar/Banner, `TakePicture` + `PickVisualMedia`, Dialog für manuellen Ort |
| Tab 2: **Train-Dex** | `TrainCatalogView` | `TrainCatalogScreen` | `RailwayProgressTrack`, Kategorie-Chips + `Fehlt N`, Sortierung, 2-Spalten-Grid (1-Spalte bei großer Schrift), Monochrom, Token-AND-Suche | Suchleiste oben (untere Karte frei erreichbar), `LazyVerticalGrid` + `NavigationBar` |
| Tab 3: **DB-Bingo** | `DBBingoView` | `DBBingoScreen` | Titel, *Alltagsnah*/*Chaos-Mix*, 3×3/4×4/5×5, Gewinnlinien, Long-Press Details & Feldtausch, optionales Speichern, Reset | `ModalBottomSheet` statt ContextMenu, `LocalHapticFeedback` |
| Tab 4: **Logbuch** | `SpottedHistoryView` | `SpottedHistoryScreen` | Switch `Sichtungen` / `DB-Bingo`, `Liste` / `Karte`, Suche, 3 Abschnitte (Offen, Altbestand `BR 423 / 430`, Bestimmt), Ticket-Karten | `SegmentedButton`, `SwipeToDismissBox`, MapLibre-Pins + `ModalBottomSheet` |
| Tab 5: **Statistiken** | `StatsView` | `StatsScreen` | Hero (Rang/Level/XP/Tz/`X/50`), *Seltenster Fund*, Fortschritt Gesamt + je Kategorie, Bingo-Bilanz, **14 Achievements**, Einstellungen | `TopAppBar`-Action für Einstellungen, `LazyColumn` |
| Zug-Detail | `TrainDetailView` | `TrainDetailScreen` | Galerie (eigene + kuratierte Fotos + Bildnachweis), Titelbild setzen/entfernen, Kennwerte, Spotter-Guide, Regionen/Betreiber, Sichtungen, Direkt-Erfassung | Nav-Route + `DirectSpotBottomSheet` |
| Bildnachweis | `PhotoAttributionDetailSheet` | `PhotoAttributionSheet` | Großfoto, Merkmal, Fotograf, Lizenz, Commons-Link | Browser-/Custom-Tab-Intent |
| Picker / Zuordnen / Bearbeiten | `TrainPickerSheet`, `IdentifySpottingSheet`, `EditSpottingSheet` | Bottom Sheets | Suche, XP-Vorschau, Unassign auf „Noch unbestimmt“ (0 XP), Datum/Zeit/Tz/Notiz/Foto | `DatePickerDialog` / `TimePickerDialog` |
| Karten-Detail & Vollbild | `MapSpotDetailSheet`, `PhotoPreviewSheet` | `ModalBottomSheet`, `PhotoPreviewScreen` | Thumbnail, Aktionen, Pinch-to-Zoom, Doppeltipp, Teilen | `transformable` + `Intent.ACTION_SEND` |
| Bingo-Archiv | `BingoHistorySheet`, `BingoArchiveDetailSheet` | `BingoArchiveDetailScreen` | KPI-Tiles, eingefrorenes Raster, Vorfallsliste, Teilen | PNG-Export via `FileProvider` |
| Einstellungen | `SettingsView` | `SettingsScreen` | Version/Build, Datenschutz, GitHub, Bildnachweise, Open-Source-Lizenzen, Backup v2 Export/Import, Lösch-Aktionen | SAF (`CreateDocument` / `OpenDocument`) |
| Share-Cards | `ShareCardRenderer` | `ShareCardRenderer` | B3-Fahrkarte & Bingo-Karte (heller Export, ohne QR/DB-Logo) | Compose → Bitmap → PNG → `FileProvider` |

---

## 3. Barrierefreiheit & Systemintegration

- **Navigation:** Predictive Back (schließt Sheet → Detail → Root-Tab), Edge-to-Edge mit korrekten `WindowInsets` (`imePadding`, `navigationBarsPadding`).
- **Berechtigungen:** Standort & Kamera erst bei Bedarf; bei Ablehnung Rationale + Link in App-Einstellungen; Mediathek ohne Storage-Permission (`PickVisualMedia`).
- **Responsive & Schriftgröße:** Kompakte 360-dp-Displays; bei großer Schriftgröße (`accessibility1` / `fontScale >= 1.5f`) 1-Spalten-Train-Dex; flexible Kartenhöhen.
- **Screenreader:** Aussagekräftige Labels für Sammelkarten, Buttons, Bingo-Zellen (`stateDescription` + Custom-Action „Feld tauschen“).
- **Reduzierte Bewegung:** Respektiert `accessibilityReduceMotion` bzw. `ANIMATOR_DURATION_SCALE == 0f`.
- **Touch-Targets:** Mindestens `44 pt` (iOS) bzw. `48 dp` (Android).
