package de.amon.trainsammler.data.seed

import androidx.room.withTransaction
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.TrainEntity
import de.amon.trainsammler.data.shared.LegacyPlaceholderDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.TrainCatalogDto

data class CatalogSeedResult(
    val insertedCount: Int,
    val updatedCount: Int,
    val legacyPlaceholderPresent: Boolean,
)

/**
 * Idempotentes Seeding der 50 aktiven Katalogzüge aus `shared/catalog/trains.json`.
 *
 * Garantien:
 * - Läuft vollständig innerhalb einer Room-Transaktion (`withTransaction`).
 * - Nutzt `INSERT OR IGNORE` + gezieltes Update der Katalogspalten (`series_code`,
 *   `commercial_name`, `rarity`, `category`, `is_legacy_entry`).
 * - Lässt `custom_cover_spotting_id` und alle bestehenden Sichtungen unberührt.
 * - Legt `legacy_s_bahn_423_430` NIEMALS ohne existierende Legacy-Sichtungen an.
 */
class CatalogDataSeeder(
    private val database: TrainSammlerDatabase,
) {
    suspend fun seed(catalog: TrainCatalogDto): CatalogSeedResult {
        val legacyId = catalog.legacy423430CatalogId
        require(legacyId == SharedResourceLoader.CANONICAL_LEGACY_ID) {
            "Unerwartete legacy423430CatalogID: '$legacyId'"
        }
        require(catalog.trains.none { it.catalogId == legacyId }) {
            "Altbestand-ID '$legacyId' darf nicht in den aktiven Katalogzügen vorkommen."
        }

        val trainDao = database.trainDao()
        val spottingDao = database.spottingDao()

        return database.withTransaction {
            var inserted = 0
            var updated = 0

            for (entry in catalog.trains) {
                val entity = TrainEntity(
                    catalogId = entry.catalogId,
                    seriesCode = entry.seriesCode,
                    commercialName = entry.commercialName,
                    rarity = entry.rarity,
                    category = entry.category,
                    isLegacyEntry = false,
                    customCoverSpottingId = null,
                )
                val rowId = trainDao.insertOrIgnore(entity)
                if (rowId != -1L) {
                    inserted++
                } else {
                    val changed = trainDao.updateCatalogFields(
                        catalogId = entry.catalogId,
                        seriesCode = entry.seriesCode,
                        commercialName = entry.commercialName,
                        rarity = entry.rarity,
                        category = entry.category,
                        isLegacyEntry = false,
                    )
                    if (changed > 0) updated++
                }
            }

            val legacySpottingCount = spottingDao.countSpottingsForTrain(legacyId)
            val legacyPresent = if (legacySpottingCount > 0) {
                ensureLegacyPlaceholderLocked(catalog.legacyPlaceholder)
                true
            } else {
                // Falls eine leere Altbestand-Zeile ohne Referenzen existiert, direkt bereinigen.
                trainDao.deleteLegacyIfUnreferenced(legacyId)
                false
            }

            CatalogSeedResult(
                insertedCount = inserted,
                updatedCount = updated,
                legacyPlaceholderPresent = legacyPresent,
            )
        }
    }

    /**
     * Legt den Altbestand-Platzhalter (`legacy_s_bahn_423_430`) innerhalb einer Transaktion nur an,
     * wenn tatsächlich eine Legacy-Sichtung persistiert oder migriert werden muss.
     */
    suspend fun ensureLegacyPlaceholderInCurrentTransaction(placeholder: LegacyPlaceholderDto) {
        ensureLegacyPlaceholderLocked(placeholder)
    }

    private suspend fun ensureLegacyPlaceholderLocked(placeholder: LegacyPlaceholderDto) {
        val trainDao = database.trainDao()
        val entity = TrainEntity(
            catalogId = placeholder.id,
            seriesCode = placeholder.seriesCode,
            commercialName = placeholder.commercialName,
            rarity = placeholder.rarity,
            category = placeholder.category,
            isLegacyEntry = true,
            customCoverSpottingId = null,
        )
        val rowId = trainDao.insertOrIgnore(entity)
        if (rowId == -1L) {
            trainDao.updateCatalogFields(
                catalogId = placeholder.id,
                seriesCode = placeholder.seriesCode,
                commercialName = placeholder.commercialName,
                rarity = placeholder.rarity,
                category = placeholder.category,
                isLegacyEntry = true,
            )
        }
    }
}
