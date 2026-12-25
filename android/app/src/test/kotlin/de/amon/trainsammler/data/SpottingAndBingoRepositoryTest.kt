package de.amon.trainsammler.data

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.repository.BingoRepository
import de.amon.trainsammler.data.repository.SpottingRepository
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.TrainCatalogDto
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.data.storage.PhotoReadResult
import de.amon.trainsammler.domain.bingo.BingoCellRecord
import de.amon.trainsammler.domain.bingo.BingoGameRecord
import de.amon.trainsammler.domain.bingo.BingoRarity
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PhotoUpdate
import de.amon.trainsammler.domain.spotting.SpottingError
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import java.io.File
import java.util.UUID
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpottingAndBingoRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: TrainSammlerDatabase
    private lateinit var seeder: CatalogDataSeeder
    private lateinit var photoFileStore: PhotoFileStore
    private lateinit var spottingRepo: SpottingRepository
    private lateinit var bingoRepo: BingoRepository
    private lateinit var catalog: TrainCatalogDto
    private lateinit var rules: GamificationRulesDto

    private val jpegV1 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x01, 0x02)
    private val jpegV2 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0x09, 0x08)

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = TrainSammlerDatabase.buildInMemory(context)
        seeder = CatalogDataSeeder(database)
        photoFileStore = PhotoFileStore(tempFolder.newFolder("files"))
        val sharedRoot = File(
            System.getProperty("trainsammler.sharedRepoDir")
                ?: error("System property trainsammler.sharedRepoDir missing"),
        )
        val json = Json {
            ignoreUnknownKeys = false
            isLenient = false
            explicitNulls = false
        }
        catalog = json.decodeFromString(sharedRoot.resolve("catalog/trains.json").readText())
        rules = json.decodeFromString(sharedRoot.resolve("rules/gamification.json").readText())
        spottingRepo = SpottingRepository(
            database = database,
            seeder = seeder,
            photoFileStore = photoFileStore,
            trainCatalogProvider = { catalog },
            gamificationRulesProvider = { rules },
        )
        bingoRepo = BingoRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun saveUnidentifiedThenIdentify_preservesMetadataAndComputesReward() = runTest {
        spottingRepo.ensureSeeded()
        val created = spottingRepo.saveUnidentifiedSpotting(
            CreateUnidentifiedSpottingRequest(
                spottedAtEpochMs = 1_700_000_000_000L,
                latitude = 50.107,
                longitude = 8.663,
                stationOrLocationName = "  Frankfurt Hbf  ",
                notes = "  Roter Zug  ",
                photoBytes = jpegV1,
            ),
        )
        assertTrue(created.isUnidentified)
        assertNotNull(created.photoFileName)
        assertEquals(PhotoReadResult.Found(jpegV1), photoFileStore.readPhoto(created.photoFileName!!))

        val reward = spottingRepo.identifySpotting(
            IdentifySpottingRequest(
                spottingId = created.id.uppercase(),
                targetTrainCatalogId = "ice_3neo",
                tzNumber = "tz 8012",
                notes = null,
                stationOrLocationName = "  ",
            ),
        )
        assertTrue(reward.isFirstCatch)
        assertTrue(reward.isNewTzUnit)
        assertEquals(1025, reward.earnedPoints)

        val stored = database.spottingDao().getSpottingById(created.id)!!
        assertEquals("ice_3neo", stored.trainCatalogId)
        assertFalse(stored.isPendingIdentification)
        assertEquals(1_700_000_000_000L, stored.spottedAtEpochMs)
        assertEquals(50.107, stored.latitude)
        assertEquals(8.663, stored.longitude)
        assertEquals("Frankfurt Hbf", stored.stationOrLocationName)
        assertEquals("Roter Zug", stored.notes)
        assertEquals("tz 8012", stored.tzNumber)
        assertEquals(created.photoFileName, stored.photoFileName)
    }

    @Test
    fun legacy423430_isKeptUntilLastSpottingMovesThenAutoDeleted() = runTest {
        spottingRepo.ensureSeeded()
        val legacyId = SharedResourceLoader.CANONICAL_LEGACY_ID
        val s1 = UUID.randomUUID().toString().lowercase()
        val s2 = UUID.randomUUID().toString().lowercase()

        database.withTransaction {
            seeder.ensureLegacyPlaceholderInCurrentTransaction(catalog.legacyPlaceholder)
            database.spottingDao().insert(
                SpottingEntity(s1, legacyId, 1_700_000_000_000L, null, null, null, "München", null, null, false),
            )
            database.spottingDao().insert(
                SpottingEntity(s2, legacyId, 1_700_000_005_000L, null, null, null, "Stuttgart", null, null, false),
            )
        }

        spottingRepo.identifySpotting(IdentifySpottingRequest(s1, "s_bahn_br423"))
        assertNotNull(database.trainDao().getTrainById(legacyId))

        spottingRepo.identifySpotting(IdentifySpottingRequest(s2, "s_bahn_br430"))
        assertNull(database.trainDao().getTrainById(legacyId))
    }

    @Test
    fun updateSpotting_unassignAndOrphanRulesAndCoverFallback() = runTest {
        spottingRepo.ensureSeeded()
        val saved = spottingRepo.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_700_000_000_000L,
                tzNumber = "8012",
                stationOrLocationName = "Köln Hbf",
                notes = "Mit Foto",
                photoBytes = jpegV1,
            ),
        )
        val spotId = saved.spotting.id
        val photoName = saved.spotting.photoFileName!!

        spottingRepo.setCustomCover("ice_3neo", spotId)
        assertEquals(spotId, database.trainDao().getTrainById("ice_3neo")?.customCoverSpottingId)

        // Replace photo atomically -> cover remains.
        spottingRepo.updateSpotting(
            UpdateSpottingRequest(
                spottingId = spotId,
                trainCatalogId = "ice_3neo",
                stationOrLocationName = "Köln Hbf",
                tzNumber = "8012",
                notes = "Foto ersetzt",
                spottedAtEpochMs = 1_700_000_001_000L,
                photoUpdate = PhotoUpdate.Replace(jpegV2),
            ),
        )
        assertEquals(PhotoReadResult.Found(jpegV2), photoFileStore.readPhoto(photoName))
        assertEquals(spotId, database.trainDao().getTrainById("ice_3neo")?.customCoverSpottingId)

        // Failed update (unknown target train) leaves existing photo intact and no temp file behind.
        var failed = false
        try {
            spottingRepo.updateSpotting(
                UpdateSpottingRequest(
                    spottingId = spotId,
                    trainCatalogId = "does_not_exist",
                    spottedAtEpochMs = 1_700_000_002_000L,
                    photoUpdate = PhotoUpdate.Replace(jpegV1),
                ),
            )
        } catch (_: SpottingError.TrainNotFound) {
            failed = true
        }
        assertTrue(failed)
        assertEquals(PhotoReadResult.Found(jpegV2), photoFileStore.readPhoto(photoName))
        assertTrue(photoFileStore.photosDir.listFiles().orEmpty().none { ".tmp." in it.name })

        // Unassigning clears custom cover and sets isPendingIdentification = true.
        val unassigned = spottingRepo.updateSpotting(
            UpdateSpottingRequest(
                spottingId = spotId,
                trainCatalogId = null,
                spottedAtEpochMs = 1_700_000_003_000L,
                photoUpdate = PhotoUpdate.Keep,
            ),
        )
        assertTrue(unassigned.isPendingIdentification)
        assertNull(database.trainDao().getTrainById("ice_3neo")?.customCoverSpottingId)

        // Updating a v2.0 unlinked orphan while keeping trainCatalogId == null preserves false!
        val orphanId = UUID.randomUUID().toString().lowercase()
        database.spottingDao().insert(
            SpottingEntity(orphanId, null, 1_700_000_004_000L, null, null, null, "Altbahnhof", "alt", null, false),
        )
        val editedOrphan = spottingRepo.updateSpotting(
            UpdateSpottingRequest(
                spottingId = orphanId,
                trainCatalogId = null,
                stationOrLocationName = "Altbahnhof Neu",
                spottedAtEpochMs = 1_700_000_004_000L,
            ),
        )
        assertFalse(editedOrphan.isPendingIdentification)
        assertTrue(editedOrphan.isLegacyUnlinked)

        // Delete removes spotting and deletes photo file after commit.
        spottingRepo.deleteSpotting(spotId)
        assertNull(database.spottingDao().getSpottingById(spotId))
        assertEquals(PhotoReadResult.Missing, photoFileStore.readPhoto(photoName))
    }

    @Test
    fun customCoverValidation_rejectsWrongTrainAndMissingPhoto() = runTest {
        spottingRepo.ensureSeeded()
        val noPhoto = spottingRepo.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_4",
                spottedAtEpochMs = 1_700_000_000_000L,
            ),
        ).spotting

        var noPhotoThrown = false
        try {
            spottingRepo.setCustomCover("ice_4", noPhoto.id)
        } catch (_: SpottingError.SpottingHasNoPhoto) {
            noPhotoThrown = true
        }
        assertTrue(noPhotoThrown)

        val withPhoto = spottingRepo.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_3",
                spottedAtEpochMs = 1_700_000_001_000L,
                photoBytes = jpegV1,
            ),
        ).spotting

        var wrongTrainThrown = false
        try {
            spottingRepo.setCustomCover("ice_4", withPhoto.id)
        } catch (_: SpottingError.SpottingDoesNotBelongToTrain) {
            wrongTrainThrown = true
        }
        assertTrue(wrongTrainThrown)

        spottingRepo.setCustomCover("ice_3", withPhoto.id)
        assertEquals(withPhoto.id, database.trainDao().getTrainById("ice_3")?.customCoverSpottingId)

        // Removing photo clears cover and deletes photo file.
        spottingRepo.updateSpotting(
            UpdateSpottingRequest(
                spottingId = withPhoto.id,
                trainCatalogId = "ice_3",
                spottedAtEpochMs = 1_700_000_001_000L,
                photoUpdate = PhotoUpdate.Remove,
            ),
        )
        assertNull(database.trainDao().getTrainById("ice_3")?.customCoverSpottingId)
        assertEquals(PhotoReadResult.Missing, photoFileStore.readPhoto(withPhoto.photoFileName!!))
    }

    @Test
    fun bingoRepository_lifecycleArchiveAndDraftCleanupWorkAtomically() = runTest {
        val g1 = sampleGame("ICE 500", startedAt = 1_000L)
        val g2 = sampleGame("ICE 501", startedAt = 2_000L)

        bingoRepo.observeActiveGame().test {
            assertNull(awaitItem())

            bingoRepo.replaceActiveGame(g1)
            val loaded1 = awaitItem()!!
            assertEquals(g1.id, loaded1.id)
            assertEquals(listOf(0, 1), loaded1.cells.map { it.positionIndex })

            // Updating game preserves cell ordering and data.
            val toggled = loaded1.copy(
                cells = loaded1.cells.map { if (it.positionIndex == 0) it.copy(isChecked = true) else it },
                isBingoAchieved = true,
                completedAtEpochMs = 1_500L,
            )
            bingoRepo.updateGame(toggled)
            val afterToggle = awaitItem()!!
            assertTrue(afterToggle.isBingoAchieved)
            assertTrue(afterToggle.cells[0].isChecked)

            // Archive current and start new active game atomically.
            bingoRepo.archiveAndStartNew(
                archivedGame = afterToggle.copy(isArchived = true),
                newActiveGame = g2,
            )
            val activeAfterArchive = awaitItem()!!
            assertEquals(g2.id, activeAfterArchive.id)
            cancelAndIgnoreRemainingEvents()
        }

        val archived = bingoRepo.observeArchivedGames()
        archived.test {
            val list = awaitItem()
            assertEquals(1, list.size)
            assertEquals(g1.id, list.single().id)
            assertTrue(list.single().isArchived)
            cancelAndIgnoreRemainingEvents()
        }

        // Extra draft cleanup keeps only the specified game ID.
        val extraDraft = sampleGame("Extra Draft", startedAt = 500L)
        bingoRepo.updateGame(extraDraft)
        assertEquals(2, bingoRepo.getDraftGames().size)
        bingoRepo.deleteExtraDraftGames(g2.id)
        assertEquals(listOf(g2.id), bingoRepo.getDraftGames().map { it.id })
    }

    private fun sampleGame(title: String, startedAt: Long): BingoGameRecord {
        val id = UUID.randomUUID().toString().lowercase()
        return BingoGameRecord(
            id = id,
            startedAtEpochMs = startedAt,
            gridSize = 3,
            travelTitle = title,
            cells = listOf(
                BingoCellRecord(
                    id = UUID.randomUUID().toString().lowercase(),
                    catalogId = "inc_1",
                    text = "Feld 1",
                    rule = "Regel 1",
                    iconKey = "time",
                    iconName = "clock",
                    rarity = BingoRarity.COMMON,
                    category = "Pünktlichkeit",
                    positionIndex = 1,
                ),
                BingoCellRecord(
                    id = UUID.randomUUID().toString().lowercase(),
                    catalogId = "inc_0",
                    text = "Feld 0",
                    rule = "Regel 0",
                    iconKey = "train",
                    iconName = "tram",
                    rarity = BingoRarity.EVERYDAY,
                    category = "Zug",
                    positionIndex = 0,
                ),
            ),
        )
    }
}
