package de.amon.trainsammler.golden

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.repository.BingoRepository
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.repository.SpottingRepository
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.ValidatedSharedBundle
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.data.storage.PhotoReadResult
import de.amon.trainsammler.domain.backup.BackupCompatibilityError
import de.amon.trainsammler.domain.backup.BackupCompatibilityMapper
import de.amon.trainsammler.domain.backup.BackupImportPlan
import de.amon.trainsammler.domain.backup.ExistingSpottingRef
import de.amon.trainsammler.domain.bingo.BingoCellRecord
import de.amon.trainsammler.domain.bingo.BingoGameEvaluator
import de.amon.trainsammler.domain.bingo.BingoGameRecord
import de.amon.trainsammler.domain.bingo.BingoIconMapper
import de.amon.trainsammler.domain.bingo.BingoRarity
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.stats.BingoStatsInput
import de.amon.trainsammler.domain.stats.StatsCalculator
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * WP5-Teilabdeckung für Golden Fixture G12:
 * Testet [BackupCompatibilityMapper] sowie die transaktionale Room- und [PhotoFileStore]-Staging-
 * und Rollback-Bereitschaft gegen ALLE 4 Backup-JSON-Dateien und `g12_expected.json`.
 *
 * Hinweis: Vollständiger produktiver SAF-Import/Export und UI folgen in WP7.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoldenFixtureG12CompatibilityTest {
    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var bundle: ValidatedSharedBundle
    private lateinit var catalogSnapshot: CatalogSnapshot

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "golden_g12_${System.nanoTime()}").apply { mkdirs() }
        bundle = GoldenFixtureSupport.loadSharedBundle()
        val loader = SharedResourceLoader(FileSystemSharedAssetSource(GoldenFixtureSupport.generatedAssetsRoot()))
        catalogSnapshot = SharedCatalogRepository(loader = loader, bundleProvider = { bundle }).loadCatalogSnapshot()
    }

    @After
    fun tearDown() {
        if (::tempDir.isInitialized && tempDir.exists()) {
            tempDir.deleteRecursively()
        }
    }

    @Serializable
    private data class G12Expected(
        val fixtureId: String,
        val files: Map<String, FileSpec>,
    ) {
        @Serializable
        data class Summary(
            val importedSpottings: Int,
            val importedBingos: Int,
            val restoredCustomCovers: Int,
        )

        @Serializable
        data class SpottingExp(
            val id: String,
            val resolvedCatalogID: String? = null,
            val isLegacyEntry: Boolean? = null,
            val category: String? = null,
            val isPendingIdentification: Boolean? = null,
            val isLegacyUnlinked: Boolean? = null,
            val isUnidentified: Boolean? = null,
            val hasPhoto: Boolean? = null,
            val isCustomCoverForTrain: Boolean? = null,
            val pointsEarned: Int,
        )

        @Serializable
        data class BingoExp(
            val id: String,
            val gridSize: Int,
            val isArchived: Boolean,
            val isBingoAchieved: Boolean,
            val checkedIncidentsCount: Int,
            val earnedXP: Int,
        )

        @Serializable
        data class FileSpec(
            val schemaVersion: Int,
            val shouldSucceed: Boolean,
            val firstImportSummary: Summary? = null,
            val reimportSummary: Summary? = null,
            val spottingExpectations: List<SpottingExp>? = null,
            val bingoExpectations: List<BingoExp>? = null,
            val spottingScore: Int? = null,
            val bingoScore: Int? = null,
            val totalScore: Int? = null,
            val br423MustRemainUnspotted: Boolean? = null,
            val br430MustRemainUnspotted: Boolean? = null,
            val orphanLegacyEntryCount: Int? = null,
            val expectedBehavior: String? = null,
            val importedSpottingsAfterError: Int? = null,
            val importedBingosAfterError: Int? = null,
            val existingDataMustBeUnchanged: Boolean? = null,
        )
    }

    private suspend fun applyPlanAtomically(
        plan: BackupImportPlan,
        database: TrainSammlerDatabase,
        seeder: CatalogDataSeeder,
        photoFileStore: PhotoFileStore,
        bingoRepository: BingoRepository,
    ) {
        val photosToStage = buildMap {
            for (spot in plan.spottingsToImport) {
                val fileName = spot.record.photoFileName
                val bytes = spot.photoBytes
                if (fileName != null && bytes != null) {
                    put(fileName, bytes)
                }
            }
        }
        val batch = photoFileStore.stageBatch(photosToStage)
        try {
            database.withTransaction {
                if (plan.needsLegacyPlaceholderTrain) {
                    seeder.ensureLegacyPlaceholderInCurrentTransaction(bundle.trainCatalog.legacyPlaceholder)
                }
                for (mappedSpot in plan.spottingsToImport) {
                    val rec = mappedSpot.record
                    database.spottingDao().insert(
                        SpottingEntity(
                            id = rec.id,
                            trainCatalogId = rec.trainCatalogId,
                            spottedAtEpochMs = rec.spottedAtEpochMs,
                            tzNumber = rec.tzNumber,
                            latitude = rec.latitude,
                            longitude = rec.longitude,
                            stationOrLocationName = rec.stationOrLocationName,
                            notes = rec.notes,
                            photoFileName = rec.photoFileName,
                            isPendingIdentification = rec.isPendingIdentification,
                        ),
                    )
                }
                for (cover in plan.customCoversToRestore) {
                    database.trainDao().setCustomCover(cover.trainCatalogId, cover.spottingId)
                }
                for (game in plan.bingoGamesToImport) {
                    val record = BingoGameRecord(
                        id = game.id,
                        startedAtEpochMs = game.startedAtEpochMs,
                        completedAtEpochMs = game.completedAtEpochMs,
                        gridSize = game.gridSize,
                        travelTitle = game.travelTitle,
                        isBingoAchieved = game.isBingoAchieved,
                        isArchived = true,
                        cells = game.cells.map { cell ->
                            val iconKey = if (cell.isJoker) {
                                BingoIconMapper.JOKER_ICON_KEY
                            } else {
                                BingoIconMapper.iconKeyForSfSymbol(cell.iconName)
                            }
                            BingoCellRecord(
                                id = cell.id,
                                catalogId = cell.catalogId,
                                text = cell.text,
                                rule = cell.rule,
                                iconKey = iconKey,
                                iconName = cell.iconName,
                                rarity = BingoRarity.fromJsonValue(cell.rarityRaw),
                                category = cell.category,
                                isChecked = cell.isChecked,
                                isJoker = cell.isJoker,
                                positionIndex = cell.positionIndex,
                                didCelebrateRare = false,
                                likelihoodPercent = cell.likelihoodPercent,
                            )
                        },
                    )
                    bingoRepository.updateGame(record)
                }
            }
            photoFileStore.commitBatch(batch)
        } catch (t: Throwable) {
            photoFileStore.rollbackBatch(batch)
            throw t
        }
    }

    @Test
    fun g12AllFourBackupFixturesMatchExpectedContract() = runTest {
        val expected = GoldenFixtureSupport.loadJson<G12Expected>(
            "shared/fixtures/backups/g12_expected.json",
        )
        assertEquals("G12", expected.fixtureId)
        assertEquals(4, expected.files.size)

        for (filename in expected.files.keys.sorted()) {
            val spec = expected.files.getValue(filename)
            val rawJson = GoldenFixtureSupport.readText("shared/fixtures/backups/$filename")
            val caseDir = File(tempDir, filename.removeSuffix(".json")).apply { mkdirs() }
            val database = TrainSammlerDatabase.buildInMemory(context)
            val photoFileStore = PhotoFileStore(baseFilesDir = caseDir)
            val seeder = CatalogDataSeeder(database)
            val spottingRepository = SpottingRepository(
                database = database,
                seeder = seeder,
                photoFileStore = photoFileStore,
                trainCatalogProvider = { bundle.trainCatalog },
                gamificationRulesProvider = { bundle.gamificationRules },
            )
            val bingoRepository = BingoRepository(database)
            spottingRepository.ensureSeeded()

            try {
                if (spec.shouldSucceed) {
                    val plan1 = BackupCompatibilityMapper.mapForImport(
                        rawJson = rawJson,
                        catalogSnapshot = catalogSnapshot,
                    )
                    assertEquals(filename, spec.schemaVersion, plan1.schemaVersion)
                    spec.firstImportSummary?.let { expSum ->
                        assertEquals(filename, expSum.importedSpottings, plan1.summary.importedSpottings)
                        assertEquals(filename, expSum.importedBingos, plan1.summary.importedBingos)
                        assertEquals(filename, expSum.restoredCustomCovers, plan1.summary.restoredCustomCovers)
                    }

                    applyPlanAtomically(plan1, database, seeder, photoFileStore, bingoRepository)

                    val trainStates = spottingRepository.observeTrainStates().first()
                    val spottings = spottingRepository.observeAllSpottings().first()
                    val archivedBingos = bingoRepository.observeArchivedGames().first()

                    val rarityMap = buildMap<String, RarityTier> {
                        catalogSnapshot.trains.forEach { put(it.catalogId, it.rarity) }
                        trainStates.forEach { putIfAbsent(it.catalogId, it.rarity) }
                    }
                    val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
                        spottings = spottings,
                        rarityByCatalogId = rarityMap,
                        rules = bundle.gamificationRules,
                    )

                    spec.spottingExpectations?.forEach { sExp ->
                        val normId = GoldenFixtureSupport.normalizeUuid(sExp.id)
                        val spot = spottings.firstOrNull { it.id == normId }
                        assertNotNull("$filename: missing spotting ${sExp.id}", spot)
                        spot!!
                        assertEquals("$filename: ${sExp.id} catalogID", sExp.resolvedCatalogID, spot.trainCatalogId)
                        sExp.isLegacyEntry?.let { isLeg ->
                            val trainState = trainStates.first { it.catalogId == spot.trainCatalogId }
                            assertEquals("$filename: ${sExp.id} isLegacyEntry", isLeg, trainState.isLegacyEntry)
                        }
                        sExp.category?.let { catRaw ->
                            val trainState = trainStates.first { it.catalogId == spot.trainCatalogId }
                            assertEquals(
                                "$filename: ${sExp.id} category",
                                TrainCategory.fromJsonValue(catRaw),
                                trainState.category,
                            )
                        }
                        sExp.isPendingIdentification?.let { pending ->
                            assertEquals("$filename: ${sExp.id} isPendingIdentification", pending, spot.isPendingIdentification)
                        }
                        sExp.isLegacyUnlinked?.let { orphan ->
                            assertEquals("$filename: ${sExp.id} isLegacyUnlinked", orphan, spot.isLegacyUnlinked)
                        }
                        sExp.isUnidentified?.let { unid ->
                            assertEquals("$filename: ${sExp.id} isUnidentified", unid, spot.isUnidentified)
                        }
                        sExp.hasPhoto?.let { hasPhoto ->
                            assertEquals("$filename: ${sExp.id} hasPhoto", hasPhoto, spot.hasPhoto)
                            if (hasPhoto) {
                                val fileName = requireNotNull(spot.photoFileName)
                                assertTrue(
                                    "$filename: photo bytes missing or invalid for ${sExp.id}",
                                    photoFileStore.readPhoto(fileName) is PhotoReadResult.Found,
                                )
                            }
                        }
                        sExp.isCustomCoverForTrain?.let { isCover ->
                            val trainState = trainStates.first { it.catalogId == spot.trainCatalogId }
                            assertEquals(
                                "$filename: ${sExp.id} isCustomCover",
                                isCover,
                                trainState.customCoverSpottingId == spot.id,
                            )
                        }
                        assertEquals("$filename: ${sExp.id} pointsEarned", sExp.pointsEarned, pointsMap[spot.id])
                    }

                    spec.bingoExpectations?.forEach { bExp ->
                        val normId = GoldenFixtureSupport.normalizeUuid(bExp.id)
                        val game = archivedBingos.firstOrNull { it.id == normId }
                        assertNotNull("$filename: missing bingo ${bExp.id}", game)
                        game!!
                        assertEquals(filename, bExp.gridSize, game.gridSize)
                        assertEquals(filename, bExp.isArchived, game.isArchived)
                        assertEquals(filename, bExp.isBingoAchieved, game.isBingoAchieved)
                        assertEquals(filename, bExp.checkedIncidentsCount, BingoGameEvaluator.checkedIncidentsCount(game))
                        assertEquals(filename, bExp.earnedXP, BingoGameEvaluator.earnedXP(game, bundle.gamificationRules))
                    }

                    val bingoStats = BingoStatsInput(
                        completedTrips = archivedBingos.size,
                        achievedBingos = archivedBingos.count { it.isBingoAchieved },
                        totalIncidents = archivedBingos.sumOf { BingoGameEvaluator.checkedIncidentsCount(it) },
                        totalBingoXP = archivedBingos.sumOf { BingoGameEvaluator.earnedXP(it, bundle.gamificationRules) },
                    )
                    val stats = StatsCalculator.computeStats(
                        activeTrains = catalogSnapshot.trains,
                        allSpottings = spottings,
                        rules = bundle.gamificationRules,
                        bingoStats = bingoStats,
                        trainStates = trainStates,
                    )
                    spec.spottingScore?.let { assertEquals("$filename: spottingScore", it, stats.spottingScore) }
                    spec.bingoScore?.let { assertEquals("$filename: bingoScore", it, stats.bingoScore) }
                    spec.totalScore?.let { assertEquals("$filename: totalScore", it, stats.totalScore) }

                    if (spec.br423MustRemainUnspotted == true) {
                        assertFalse(filename, spottings.any { it.trainCatalogId == "s_bahn_br423" })
                    }
                    if (spec.br430MustRemainUnspotted == true) {
                        assertFalse(filename, spottings.any { it.trainCatalogId == "s_bahn_br430" })
                    }
                    spec.orphanLegacyEntryCount?.let { expectedOrphanCount ->
                        assertEquals(
                            "$filename: orphanLegacyEntryCount",
                            expectedOrphanCount,
                            trainStates.count { it.isLegacyEntry },
                        )
                    }

                    // Reimport-Idempotenz
                    spec.reimportSummary?.let { expReimport ->
                        val existingRefs = spottings.map {
                            ExistingSpottingRef(id = it.id, trainCatalogId = it.trainCatalogId, hasPhoto = it.hasPhoto)
                        }
                        val existingCovers = trainStates
                            .mapNotNull { st -> st.customCoverSpottingId?.let { st.catalogId to it } }
                            .toMap()
                        val plan2 = BackupCompatibilityMapper.mapForImport(
                            rawJson = rawJson,
                            catalogSnapshot = catalogSnapshot,
                            existingSpottings = existingRefs,
                            existingBingoIds = archivedBingos.map { it.id }.toSet(),
                            existingCustomCoverByTrainId = existingCovers,
                        )
                        assertEquals("$filename: reimport spottings", expReimport.importedSpottings, plan2.summary.importedSpottings)
                        assertEquals("$filename: reimport bingos", expReimport.importedBingos, plan2.summary.importedBingos)
                        assertEquals("$filename: reimport covers", expReimport.restoredCustomCovers, plan2.summary.restoredCustomCovers)
                    }
                } else {
                    assertEquals(filename, "atomic_rollback", spec.expectedBehavior)
                    val existing = spottingRepository.saveSpotting(
                        CreateSpottingRequest(
                            trainCatalogId = "ice_3neo",
                            spottedAtEpochMs = 1_780_300_800_000L,
                            notes = "Bestand",
                        ),
                    )
                    try {
                        val plan = BackupCompatibilityMapper.mapForImport(
                            rawJson = rawJson,
                            catalogSnapshot = catalogSnapshot,
                        )
                        applyPlanAtomically(plan, database, seeder, photoFileStore, bingoRepository)
                        fail("$filename: expected BackupCompatibilityError.InvalidBase64Photo")
                    } catch (_: BackupCompatibilityError.InvalidBase64Photo) {
                        // expected atomic rejection before any DB/file mutation
                    }

                    val remainingSpottings = spottingRepository.observeAllSpottings().first()
                    val remainingBingos = bingoRepository.observeArchivedGames().first()
                    assertEquals(filename, spec.importedBingosAfterError ?: 0, remainingBingos.size)
                    if (spec.existingDataMustBeUnchanged == true) {
                        assertEquals(filename, 1 + (spec.importedSpottingsAfterError ?: 0), remainingSpottings.size)
                        assertEquals(filename, existing.spotting.id, remainingSpottings.single().id)
                        assertEquals(filename, "Bestand", remainingSpottings.single().notes)
                    }
                    assertTrue(
                        "$filename: no leftover temp files",
                        photoFileStore.photosDir.listFiles().orEmpty().isEmpty(),
                    )
                }
            } finally {
                database.close()
            }
        }
    }
}
