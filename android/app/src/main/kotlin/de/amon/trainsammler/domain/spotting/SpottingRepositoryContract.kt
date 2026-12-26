package de.amon.trainsammler.domain.spotting

import de.amon.trainsammler.data.storage.OrphanCleanupResult
import kotlinx.coroutines.flow.Flow

/**
 * Repository-Vertrag zwischen Domäne/UI und der Room-/Dateisystem-Persistenz (`@persistence`).
 *
 * Wichtige Invarianten für Implementierungen:
 * - Alle IDs werden kanonisch in Kleinbuchstaben-UUIDs normalisiert (`UuidNormalizer.normalize`).
 * - `identifySpotting` wirft [SpottingError.AlreadyIdentified], wenn die Sichtung weder
 *   unbestimmt, noch legacy-unverknüpft, noch dem Altbestand-Platzhalter zugeordnet ist.
 * - `identifySpotting`, `saveSpotting` und `updateSpotting` werfen [SpottingError.CannotAssignLegacyEntry],
 *   wenn als Ziel ein Altbestand-Platzhalter angegeben wird (Ausnahme bei `updateSpotting`:
 *   Sichtung bleibt unverändert auf demselben Altbestand-Eintrag).
 * - Beim Verschieben oder Löschen der letzten Sichtung von `legacy_s_bahn_423_430` wird der
 *   Altbestand-Eintrag atomar entfernt.
 * - Bei `updateSpotting` mit `trainCatalogId == null`: war vorher ein Zug zugeordnet,
 *   wechselt `isPendingIdentification` auf `true` (0 XP); war `trainCatalogId` bereits `null`,
 *   bleibt der bisherige Flag-Wert erhalten (v2.0-Waise behält `false` / 50 XP).
 * - `customCoverSpottingId` wird zurückgesetzt, sobald die referenzierte Sichtung gelöscht,
 *   einem anderen Zug zugeordnet oder ihr Foto entfernt wird.
 * - Bei `identifySpotting`: `tzNumber`, `notes` und `stationOrLocationName` überschreiben
 *   bestehende Werte nur, wenn nach `trim()` nicht leer/null (analog iOS `tzNumber.map(normalizedOptional) ?? normalizedOptional(spot.tzNumber)`).
 * - Neue und ersetzte Fotodateien erhalten eindeutige Dateinamen, werden vor der DB-Transaktion
 *   vollständig `fsync`-gesichert geschrieben und bei Rollback/Cancellation rückstandsfrei entfernt;
 *   ersetzte oder gelöschte Altdateien werden erst nach erfolgreichem DB-Commit gelöscht.
 */
interface SpottingRepositoryContract {
    fun observeAllSpottings(): Flow<List<SpottingRecord>>
    fun observeTrainStates(): Flow<List<PersistedTrainState>>
    suspend fun ensureSeeded()
    suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult
    suspend fun saveUnidentifiedSpotting(request: CreateUnidentifiedSpottingRequest): SpottingRecord
    suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult
    suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord
    suspend fun deleteSpotting(spottingId: String)
    suspend fun setCustomCover(trainCatalogId: String, spottingId: String)
    suspend fun clearCustomCover(trainCatalogId: String)
    suspend fun reconcileOrphanPhotos(minTempAgeMs: Long = 0L): OrphanCleanupResult
}
