package de.amon.trainsammler.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteStatement
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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

        // Replace photo atomically -> cover remains, new unique filename is persisted, old file is deleted.
        val replaced = spottingRepo.updateSpotting(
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
        val replacedPhotoName = replaced.photoFileName!!
        assertNotEquals(photoName, replacedPhotoName)
        assertEquals(PhotoReadResult.Missing, photoFileStore.readPhoto(photoName))
        assertEquals(PhotoReadResult.Found(jpegV2), photoFileStore.readPhoto(replacedPhotoName))
        assertEquals(spotId, database.trainDao().getTrainById("ice_3neo")?.customCoverSpottingId)

        // Failed update (unknown target train) leaves existing photo intact and no orphan/temp file behind.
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
        assertEquals(PhotoReadResult.Found(jpegV2), photoFileStore.readPhoto(replacedPhotoName))
        assertEquals(
            setOf(replacedPhotoName),
            photoFileStore.photosDir.listFiles().orEmpty().map { it.name }.toSet(),
        )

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
        assertEquals(PhotoReadResult.Missing, photoFileStore.readPhoto(replacedPhotoName))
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

    @Test
    fun photoIntegrity_corruptBytesAndFailedTransactionsLeaveZeroDanglingReferences() = runTest {
        spottingRepo.ensureSeeded()
        val corruptBytes = "definitely-not-a-jpeg".toByteArray()

        // 1. Corrupt bytes on saveSpotting -> rejected before DB insert, 0 rows, 0 files.
        var saveCorruptRejected = false
        try {
            spottingRepo.saveSpotting(
                CreateSpottingRequest(
                    trainCatalogId = "ice_3neo",
                    spottedAtEpochMs = 1_700_000_000_000L,
                    photoBytes = corruptBytes,
                ),
            )
        } catch (_: IllegalArgumentException) {
            saveCorruptRejected = true
        }
        assertTrue(saveCorruptRejected)
        assertTrue(database.spottingDao().getAllSpottings().isEmpty())
        assertTrue(photoFileStore.photosDir.listFiles().orEmpty().isEmpty())

        // 2. Valid photo with unknown train -> DB transaction fails, prepared file is rolled back.
        var unknownTrainFailed = false
        try {
            spottingRepo.saveSpotting(
                CreateSpottingRequest(
                    trainCatalogId = "unknown_catalog_id",
                    spottedAtEpochMs = 1_700_000_000_000L,
                    photoBytes = jpegV1,
                ),
            )
        } catch (_: SpottingError.TrainNotFound) {
            unknownTrainFailed = true
        }
        assertTrue(unknownTrainFailed)
        assertTrue(database.spottingDao().getAllSpottings().isEmpty())
        assertTrue(photoFileStore.photosDir.listFiles().orEmpty().isEmpty())

        // 3. Valid baseline spotting with photo, followed by failed Replace(corrupt) -> original untouched.
        val baseline = spottingRepo.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_4",
                spottedAtEpochMs = 1_700_000_010_000L,
                photoBytes = jpegV1,
            ),
        ).spotting
        val baselineFile = baseline.photoFileName!!

        var replaceCorruptRejected = false
        try {
            spottingRepo.updateSpotting(
                UpdateSpottingRequest(
                    spottingId = baseline.id,
                    trainCatalogId = "ice_4",
                    spottedAtEpochMs = 1_700_000_011_000L,
                    photoUpdate = PhotoUpdate.Replace(corruptBytes),
                ),
            )
        } catch (_: IllegalArgumentException) {
            replaceCorruptRejected = true
        }
        assertTrue(replaceCorruptRejected)
        assertEquals(baselineFile, database.spottingDao().getSpottingById(baseline.id)?.photoFileName)
        assertEquals(PhotoReadResult.Found(jpegV1), photoFileStore.readPhoto(baselineFile))

        val cleanup = spottingRepo.reconcileOrphanPhotos()
        assertTrue(cleanup.deletedOrphanPhotos.isEmpty())
        assertTrue(cleanup.deletedTempFiles.isEmpty())
    }

    @Test
    fun photoIntegrity_cancellationAndConcurrentReconcileNeverCreateDanglingReferencesOrLosePhotos() = runTest {
        spottingRepo.ensureSeeded()

        val anchor = spottingRepo.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_700_000_000_000L,
                photoBytes = jpegV1,
            ),
        ).spotting

        // Run real multi-threaded concurrent saves, photo replacements, cancellations, and orphan reconciliations.
        withContext(Dispatchers.Default) {
            coroutineScope {
                val saveJobs = (0 until 20).map { idx ->
                    async {
                        val job = launch {
                            spottingRepo.saveSpotting(
                                CreateSpottingRequest(
                                    trainCatalogId = "ice_4",
                                    spottedAtEpochMs = 1_700_000_100_000L + idx,
                                    notes = "Concurrent-$idx",
                                    photoBytes = if (idx % 2 == 0) jpegV1 else jpegV2,
                                ),
                            )
                        }
                        if (idx % 4 == 0) {
                            delay((idx % 3).toLong())
                            job.cancel(CancellationException("Simulated mid-flight cancellation $idx"))
                        }
                        job.join()
                    }
                }

                val replaceJobs = (0 until 12).map { idx ->
                    async {
                        val replacementBytes = byteArrayOf(
                            0xFF.toByte(),
                            0xD8.toByte(),
                            0xFF.toByte(),
                            0xE0.toByte(),
                            idx.toByte(),
                            0x7F,
                        )
                        val job = launch {
                            spottingRepo.updateSpotting(
                                UpdateSpottingRequest(
                                    spottingId = anchor.id,
                                    trainCatalogId = "ice_3neo",
                                    notes = "Replace-$idx",
                                    spottedAtEpochMs = 1_700_000_200_000L + idx,
                                    photoUpdate = PhotoUpdate.Replace(replacementBytes),
                                ),
                            )
                        }
                        if (idx % 3 == 0) {
                            job.cancel(CancellationException("Simulated replace cancellation $idx"))
                        }
                        job.join()
                    }
                }

                val reconcileJobs = (0 until 10).map {
                    async {
                        spottingRepo.reconcileOrphanPhotos()
                    }
                }

                (saveJobs + replaceJobs + reconcileJobs).awaitAll()
            }
        }

        // Final coordinated reconciliation cleans up any residue from cancelled pre-commit writes.
        spottingRepo.reconcileOrphanPhotos()

        val persisted = database.spottingDao().getAllSpottings()
        assertTrue(persisted.isNotEmpty())

        // CRITICAL INVARIANT 1: Every single DB row with photoFileName MUST resolve to a valid, non-missing JPEG file.
        val referencedNames = mutableSetOf<String>()
        for (spot in persisted) {
            val fileName = spot.photoFileName
            assertNotNull("Expected non-null photoFileName for ${spot.id}", fileName)
            referencedNames += fileName!!
            val readResult = photoFileStore.readPhoto(fileName)
            assertTrue(
                "Dangling or corrupted DB photo reference '$fileName' for spotting ${spot.id}: $readResult",
                readResult is PhotoReadResult.Found,
            )
        }

        // CRITICAL INVARIANT 2: Exact 1:1 bijection between files on disk and DB photo_file_name references.
        val diskFiles = photoFileStore.photosDir.listFiles().orEmpty().map { it.name }.toSet()
        assertEquals(referencedNames, diskFiles)
    }

    @Test
    fun saveSpotting_sanitizesInvalidAndHalfNullCoordinates() = runTest {
        spottingRepo.ensureSeeded()

        val invalidCases = listOf(
            Double.NaN to 8.6,
            50.1 to Double.NEGATIVE_INFINITY,
            91.0 to 8.6,
            50.1 to -181.0,
            50.1 to null,
            null to 8.6,
        )

        for ((lat, lon) in invalidCases) {
            val saved = spottingRepo.saveSpotting(
                CreateSpottingRequest(
                    trainCatalogId = "ice_1",
                    spottedAtEpochMs = 1_700_000_000_000L,
                    latitude = lat,
                    longitude = lon,
                ),
            ).spotting
            assertNull(saved.latitude)
            assertNull(saved.longitude)

            val pending = spottingRepo.saveUnidentifiedSpotting(
                CreateUnidentifiedSpottingRequest(
                    spottedAtEpochMs = 1_700_000_001_000L,
                    latitude = lat,
                    longitude = lon,
                ),
            )
            assertNull(pending.latitude)
            assertNull(pending.longitude)
        }
    }

    @Test(timeout = 30_000L)
    fun photoIntegrity_postCommitCancellationOnDispatcherSwitch_neverDeletesCommittedPhoto() {
        runPostCommitCancellationHarness(
            barrierTimeoutMs = 5_000L,
            joinTimeoutMs = 10_000L,
            barrierNoOp = Runnable {},
        )
    }

    @Test(timeout = 10_000L)
    fun postCommitCancellationBarrier_timeoutOrStuckCallerNeverHangsAndFailsWithClearAssertion() {
        // 1. Transiente Barriere-TimeoutException: txRunnable.run() darf NICHT übersprungen werden
        //    (sonst hängt startTransactionCoroutine unter NonCancellable unbegrenzt), muss aber
        //    trotzdem deterministisch mit aussagekräftigem AssertionError + TimeoutException-Cause fehlschlagen.
        var transientFailure: AssertionError? = null
        try {
            runPostCommitCancellationHarness(
                barrierTimeoutMs = 25L,
                joinTimeoutMs = 3_000L,
                barrierNoOp = Runnable { Thread.sleep(120L) },
            )
            fail("Erwarteter AssertionError bei Barriere-Timeout blieb aus")
        } catch (expected: AssertionError) {
            transientFailure = expected
        }
        assertNotNull(transientFailure)
        assertTrue(
            "Fehlermeldung muss auf die Transaktionsbarriere hinweisen: ${transientFailure?.message}",
            transientFailure!!.message.orEmpty().contains("Transaktionsbarriere"),
        )
        assertTrue(
            "Ursache muss TimeoutException sein, war: ${transientFailure.cause}",
            transientFailure.cause is TimeoutException,
        )

        // 2. Dauerhaft blockierter Caller-Thread: selbst wenn callerExecutor komplett feststeckt,
        //    bricht withTimeout(joinTimeoutMs) { j.join() } zeitlich begrenzt ab und räumt im
        //    finally-Block alle drei Executors sauber auf.
        val releaseWedgedCaller = CountDownLatch(1)
        var wedgedFailure: AssertionError? = null
        try {
            runPostCommitCancellationHarness(
                barrierTimeoutMs = 25L,
                joinTimeoutMs = 150L,
                barrierNoOp = Runnable {
                    releaseWedgedCaller.await(5, TimeUnit.SECONDS)
                },
            )
            fail("Erwarteter AssertionError bei blockiertem Caller-Thread blieb aus")
        } catch (expected: AssertionError) {
            wedgedFailure = expected
        } finally {
            releaseWedgedCaller.countDown()
        }
        assertNotNull(wedgedFailure)
        assertTrue(
            "Fehlermeldung muss Timeout/Transaktionsbarriere nennen: ${wedgedFailure?.message}",
            wedgedFailure!!.message.orEmpty().contains("Transaktionsbarriere") ||
                wedgedFailure.message.orEmpty().contains("Zeitüberschreitung"),
        )
        assertTrue(
            "Ursache muss TimeoutException oder TimeoutCancellationException sein, war: ${wedgedFailure.cause}",
            wedgedFailure.cause is TimeoutException || wedgedFailure.cause is TimeoutCancellationException,
        )
    }

    private fun runPostCommitCancellationHarness(
        barrierTimeoutMs: Long,
        joinTimeoutMs: Long,
        barrierNoOp: Runnable,
    ) {
        val context: Context = ApplicationProvider.getApplicationContext()
        val callerThread = AtomicReference<Thread?>()
        val callerExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "post-commit-cancel-caller").also { callerThread.set(it) }
        }
        val queryExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "post-commit-cancel-query")
        }
        val transactionWorker = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "post-commit-cancel-tx")
        }
        val baseDispatcher = callerExecutor.asCoroutineDispatcher()
        val awaitCallerSuspensionBarrier = AtomicBoolean(false)
        val barrierFailure = AtomicReference<Throwable?>(null)

        // Gekapselter TransactionExecutor mit deterministischer FIFO-Barriere:
        // RoomDatabaseKt.startTransactionCoroutine ruft transactionExecutor.execute(txRunnable)
        // auf dem Caller-Thread auf, BEVOR CancellableContinuationImpl.getResult() / trySuspend()
        // erreicht wird. Das Einreihen eines Tasks auf dem einthreadigen callerExecutor wartet
        // exakt so lange, bis der laufende Coroutine-Schritt getResult() (SUSPENDED) verlassen
        // hat und zur Event-Loop zurückgekehrt ist.
        // WICHTIG: Bei einem Barriere-Fehler (z. B. TimeoutException) wird der Fehler in
        // barrierFailure festgehalten, txRunnable.run() aber im finally-Block IMMER ausgeführt,
        // damit Rooms Continuation unter withContext(NonCancellable) niemals verwaist.
        val gatedTransactionExecutor = Executor { txRunnable ->
            try {
                transactionWorker.execute {
                    try {
                        if (awaitCallerSuspensionBarrier.get() && Thread.currentThread() !== callerThread.get()) {
                            callerExecutor.submit(barrierNoOp).get(barrierTimeoutMs, TimeUnit.MILLISECONDS)
                        }
                    } catch (t: Throwable) {
                        if (t is InterruptedException) {
                            Thread.currentThread().interrupt()
                        }
                        barrierFailure.compareAndSet(null, t)
                    } finally {
                        txRunnable.run()
                    }
                }
            } catch (rejected: Throwable) {
                barrierFailure.compareAndSet(null, rejected)
                throw rejected
            }
        }

        val isolatedDb = Room.inMemoryDatabaseBuilder(context, TrainSammlerDatabase::class.java)
            .setQueryExecutor(queryExecutor)
            .setTransactionExecutor(gatedTransactionExecutor)
            .build()
        val isolatedStore = PhotoFileStore(tempFolder.newFolder())
        val isolatedRepo = SpottingRepository(
            database = isolatedDb,
            seeder = CatalogDataSeeder(isolatedDb),
            photoFileStore = isolatedStore,
            trainCatalogProvider = { catalog },
            gamificationRulesProvider = { rules },
        )

        suspend fun runGatedPostCommitCase(
            label: String,
            dispatcher: PostCommitCancellingDispatcher,
            block: suspend () -> Unit,
        ): Job {
            val uncaughtJobError = AtomicReference<Throwable?>(null)
            val errorHandler = CoroutineExceptionHandler { _, throwable ->
                uncaughtJobError.compareAndSet(null, throwable)
            }
            awaitCallerSuspensionBarrier.set(true)
            val job = try {
                val j = CoroutineScope(SupervisorJob() + dispatcher + errorHandler).launch(
                    start = CoroutineStart.LAZY,
                ) {
                    block()
                }
                dispatcher.jobToCancelOnPostCommitResume = j
                j.start()
                try {
                    withTimeout(joinTimeoutMs) {
                        j.join()
                    }
                } catch (joinTimeout: TimeoutCancellationException) {
                    val cause = barrierFailure.getAndSet(null) ?: uncaughtJobError.get() ?: joinTimeout
                    throw AssertionError(
                        "Zeitüberschreitung (${joinTimeoutMs} ms) beim Warten auf Coroutine-Abschluss " +
                            "in $label (Transaktionsbarriere-Status geprüft)",
                        cause,
                    )
                }
                j
            } finally {
                awaitCallerSuspensionBarrier.set(false)
            }

            barrierFailure.getAndSet(null)?.let { infraError ->
                throw AssertionError(
                    "Test-Infrastrukturfehler in der Post-Commit-Transaktionsbarriere ($label)",
                    infraError,
                )
            }
            uncaughtJobError.get()?.let { unexpected ->
                throw AssertionError("Unerwartete Exception in $label", unexpected)
            }
            return job
        }

        try {
            runBlocking {
                isolatedRepo.ensureSeeded()
                val baselineForReplace = isolatedRepo.saveSpotting(
                    CreateSpottingRequest(
                        trainCatalogId = "ice_3neo",
                        spottedAtEpochMs = 1_700_000_000_000L,
                        notes = "baseline-before-replace",
                        photoBytes = jpegV1,
                    ),
                ).spotting

                fun hasCommittedMarker(marker: String): Boolean =
                    isolatedDb.openHelper.readableDatabase
                        .query("SELECT COUNT(*) FROM spottings WHERE notes = ?", arrayOf<Any>(marker))
                        .use { cursor -> cursor.moveToFirst() && cursor.getInt(0) > 0 }

                // 1. saveSpotting: cancel caller Job at the exact dispatcher switch AFTER SQLite COMMIT
                run {
                    val marker = "det-post-commit-save"
                    val dispatcher = PostCommitCancellingDispatcher(baseDispatcher) { hasCommittedMarker(marker) }
                    val job = runGatedPostCommitCase("saveSpotting", dispatcher) {
                        isolatedRepo.saveSpotting(
                            CreateSpottingRequest(
                                trainCatalogId = "ice_4",
                                spottedAtEpochMs = 1_700_000_010_000L,
                                notes = marker,
                                photoBytes = jpegV1,
                            ),
                        )
                    }

                    assertTrue("Post-commit cancellation hook must fire for saveSpotting", dispatcher.triggered.get())
                    assertTrue("Caller job must be cancelled for saveSpotting", job.isCancelled)
                    val row = isolatedDb.spottingDao().getAllSpottings().single { it.notes == marker }
                    assertNotNull(row.photoFileName)
                    assertEquals(PhotoReadResult.Found(jpegV1), isolatedStore.readPhoto(row.photoFileName!!))
                }

                // 2. saveUnidentifiedSpotting: cancel caller Job at the exact dispatcher switch AFTER SQLite COMMIT
                run {
                    val marker = "det-post-commit-unidentified"
                    val dispatcher = PostCommitCancellingDispatcher(baseDispatcher) { hasCommittedMarker(marker) }
                    val job = runGatedPostCommitCase("saveUnidentifiedSpotting", dispatcher) {
                        isolatedRepo.saveUnidentifiedSpotting(
                            CreateUnidentifiedSpottingRequest(
                                spottedAtEpochMs = 1_700_000_020_000L,
                                notes = marker,
                                photoBytes = jpegV2,
                            ),
                        )
                    }

                    assertTrue(
                        "Post-commit cancellation hook must fire for saveUnidentifiedSpotting",
                        dispatcher.triggered.get(),
                    )
                    assertTrue("Caller job must be cancelled for saveUnidentifiedSpotting", job.isCancelled)
                    val row = isolatedDb.spottingDao().getAllSpottings().single { it.notes == marker }
                    assertNotNull(row.photoFileName)
                    assertEquals(PhotoReadResult.Found(jpegV2), isolatedStore.readPhoto(row.photoFileName!!))
                }

                // 3. updateSpotting(PhotoUpdate.Replace): cancel caller Job at dispatcher switch AFTER SQLite COMMIT
                run {
                    val marker = "det-post-commit-replace"
                    val dispatcher = PostCommitCancellingDispatcher(baseDispatcher) { hasCommittedMarker(marker) }
                    val job = runGatedPostCommitCase("updateSpotting", dispatcher) {
                        isolatedRepo.updateSpotting(
                            UpdateSpottingRequest(
                                spottingId = baselineForReplace.id,
                                trainCatalogId = "ice_3neo",
                                notes = marker,
                                spottedAtEpochMs = 1_700_000_030_000L,
                                photoUpdate = PhotoUpdate.Replace(jpegV2),
                            ),
                        )
                    }

                    assertTrue(
                        "Post-commit cancellation hook must fire for updateSpotting",
                        dispatcher.triggered.get(),
                    )
                    assertTrue("Caller job must be cancelled for updateSpotting", job.isCancelled)
                    val row = isolatedDb.spottingDao().getSpottingById(baselineForReplace.id)!!
                    assertEquals(marker, row.notes)
                    assertNotNull(row.photoFileName)
                    assertEquals(PhotoReadResult.Found(jpegV2), isolatedStore.readPhoto(row.photoFileName!!))
                    assertEquals(PhotoReadResult.Missing, isolatedStore.readPhoto(baselineForReplace.photoFileName!!))
                }

                // 4. Pre-commit cancellation (before entering DB transaction): leaves 0 new DB rows and 0 orphan files
                run {
                    val countBefore = isolatedDb.spottingDao().getAllSpottings().size
                    val filesBefore = isolatedStore.photosDir.listFiles().orEmpty().map { it.name }.toSet()
                    val preCancelledJob = SupervisorJob().apply { cancel(CancellationException("Pre-cancelled")) }
                    var threwCancellation = false
                    try {
                        withContext(baseDispatcher + preCancelledJob) {
                            isolatedRepo.saveSpotting(
                                CreateSpottingRequest(
                                    trainCatalogId = "ice_1",
                                    spottedAtEpochMs = 1_700_000_040_000L,
                                    notes = "must-not-commit",
                                    photoBytes = jpegV1,
                                ),
                            )
                        }
                    } catch (_: CancellationException) {
                        threwCancellation = true
                    }
                    assertTrue(threwCancellation)
                    assertEquals(countBefore, isolatedDb.spottingDao().getAllSpottings().size)
                    assertEquals(filesBefore, isolatedStore.photosDir.listFiles().orEmpty().map { it.name }.toSet())
                }
            }
        } finally {
            awaitCallerSuspensionBarrier.set(false)
            transactionWorker.shutdown()
            if (!transactionWorker.awaitTermination(5, TimeUnit.SECONDS)) {
                transactionWorker.shutdownNow()
                transactionWorker.awaitTermination(2, TimeUnit.SECONDS)
            }
            queryExecutor.shutdown()
            if (!queryExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                queryExecutor.shutdownNow()
                queryExecutor.awaitTermination(2, TimeUnit.SECONDS)
            }
            runCatching { isolatedDb.close() }
            runCatching { baseDispatcher.close() }
            callerExecutor.shutdownNow()
            callerExecutor.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun photoIntegrity_postCommitAndAmbiguousEndTransactionExceptions_neverLoseReferencedPhotos() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dbFile = tempFolder.newFile("post-commit-fault.db")
        val failAfterNextSpottingCommit = AtomicBoolean(false)
        val failAtSetTransactionSuccessful = AtomicBoolean(false)

        val faultFactory = SupportSQLiteOpenHelper.Factory { config ->
            val delegateHelper = FrameworkSQLiteOpenHelperFactory().create(config)
            object : SupportSQLiteOpenHelper by delegateHelper {
                private val spottingWriteInActiveTx = AtomicBoolean(false)
                private val txDepth = AtomicInteger(0)
                private val wrappedWritableDb: SupportSQLiteDatabase by lazy {
                    val realDb = delegateHelper.writableDatabase
                    object : SupportSQLiteDatabase by realDb {
                        override fun beginTransaction() {
                            realDb.beginTransaction()
                            txDepth.incrementAndGet()
                        }

                        override fun beginTransactionNonExclusive() {
                            realDb.beginTransactionNonExclusive()
                            txDepth.incrementAndGet()
                        }

                        override fun beginTransactionReadOnly() {
                            realDb.beginTransactionReadOnly()
                            txDepth.incrementAndGet()
                        }

                        override fun compileStatement(sql: String): SupportSQLiteStatement {
                            if (sql.contains("`spottings`") &&
                                (sql.startsWith("INSERT") || sql.startsWith("UPDATE"))
                            ) {
                                spottingWriteInActiveTx.set(true)
                            }
                            return realDb.compileStatement(sql)
                        }

                        override fun setTransactionSuccessful() {
                            if (txDepth.get() == 1 &&
                                spottingWriteInActiveTx.get() &&
                                failAtSetTransactionSuccessful.compareAndSet(true, false)
                            ) {
                                // Outer transaction's setTransactionSuccessful(): `enteredCommitPhase` is already true,
                                // and throwing here causes Room's outer finally { endTransaction() } to cleanly ROLL BACK!
                                throw IllegalStateException("Simulated ambiguous commit-phase failure with rollback")
                            }
                            realDb.setTransactionSuccessful()
                        }

                        override fun endTransaction() {
                            val hadSpottingWrite = spottingWriteInActiveTx.get()
                            realDb.endTransaction()
                            val remainingDepth = txDepth.decrementAndGet().coerceAtLeast(0)
                            txDepth.set(remainingDepth)
                            if (remainingDepth == 0) {
                                spottingWriteInActiveTx.set(false)
                                if (hadSpottingWrite && failAfterNextSpottingCommit.compareAndSet(true, false)) {
                                    // Durable SQLite COMMIT already succeeded, then an exception escapes endTransaction!
                                    throw IllegalStateException("Simulated post-commit exception after SQLite COMMIT")
                                }
                            }
                        }
                    }
                }

                override val writableDatabase: SupportSQLiteDatabase
                    get() = wrappedWritableDb
            }
        }

        val faultDb = Room.databaseBuilder(context, TrainSammlerDatabase::class.java, dbFile.absolutePath)
            .openHelperFactory(faultFactory)
            .build()
        val faultSeeder = CatalogDataSeeder(faultDb)
        val faultStore = PhotoFileStore(tempFolder.newFolder("fault_photos"))
        val faultRepo = SpottingRepository(
            database = faultDb,
            seeder = faultSeeder,
            photoFileStore = faultStore,
            trainCatalogProvider = { catalog },
            gamificationRulesProvider = { rules },
        )

        try {
            faultRepo.ensureSeeded()

            // 1. saveSpotting throws AFTER SQLite COMMIT -> committed photo MUST remain readable on disk!
            failAfterNextSpottingCommit.set(true)
            var saveThrew = false
            try {
                faultRepo.saveSpotting(
                    CreateSpottingRequest(
                        trainCatalogId = "ice_3neo",
                        spottedAtEpochMs = 1_700_000_100_000L,
                        notes = "fault-save",
                        photoBytes = jpegV1,
                    ),
                )
            } catch (_: IllegalStateException) {
                saveThrew = true
            }
            assertTrue(saveThrew)
            val savedRow = faultDb.spottingDao().getAllSpottings().single { it.notes == "fault-save" }
            assertNotNull(savedRow.photoFileName)
            assertEquals(PhotoReadResult.Found(jpegV1), faultStore.readPhoto(savedRow.photoFileName!!))

            // 2. saveUnidentifiedSpotting throws AFTER SQLite COMMIT -> committed photo MUST remain readable!
            failAfterNextSpottingCommit.set(true)
            var unidThrew = false
            try {
                faultRepo.saveUnidentifiedSpotting(
                    CreateUnidentifiedSpottingRequest(
                        spottedAtEpochMs = 1_700_000_200_000L,
                        notes = "fault-unidentified",
                        photoBytes = jpegV2,
                    ),
                )
            } catch (_: IllegalStateException) {
                unidThrew = true
            }
            assertTrue(unidThrew)
            val unidRow = faultDb.spottingDao().getAllSpottings().single { it.notes == "fault-unidentified" }
            assertNotNull(unidRow.photoFileName)
            assertEquals(PhotoReadResult.Found(jpegV2), faultStore.readPhoto(unidRow.photoFileName!!))

            // 3. updateSpotting(Replace) throws AFTER SQLite COMMIT -> newly committed photo MUST remain readable!
            failAfterNextSpottingCommit.set(true)
            var updateThrew = false
            try {
                faultRepo.updateSpotting(
                    UpdateSpottingRequest(
                        spottingId = savedRow.id,
                        trainCatalogId = "ice_3neo",
                        notes = "fault-replaced",
                        spottedAtEpochMs = 1_700_000_300_000L,
                        photoUpdate = PhotoUpdate.Replace(jpegV2),
                    ),
                )
            } catch (_: IllegalStateException) {
                updateThrew = true
            }
            assertTrue(updateThrew)
            val replacedRow = faultDb.spottingDao().getSpottingById(savedRow.id)!!
            assertEquals("fault-replaced", replacedRow.notes)
            assertNotNull(replacedRow.photoFileName)
            assertEquals(PhotoReadResult.Found(jpegV2), faultStore.readPhoto(replacedRow.photoFileName!!))
            // Old replaced photo was also NOT prematurely deleted when commit outcome was ambiguous,
            // and is cleanly collected by subsequent orphan reconciliation!
            assertEquals(PhotoReadResult.Found(jpegV1), faultStore.readPhoto(savedRow.photoFileName!!))

            val cleanupAfterPostCommitFault = faultRepo.reconcileOrphanPhotos()
            assertEquals(listOf(savedRow.photoFileName!!), cleanupAfterPostCommitFault.deletedOrphanPhotos)
            assertEquals(PhotoReadResult.Found(jpegV2), faultStore.readPhoto(replacedRow.photoFileName!!))
            assertEquals(PhotoReadResult.Found(jpegV2), faultStore.readPhoto(unidRow.photoFileName!!))

            // 4. Ambiguous commit-phase failure where SQLite actually ROLLED BACK (`enteredCommitPhase == true`,
            //    `setTransactionSuccessful()` throws -> Room rolls back):
            //    The still-referenced previous photo (`replacedRow.photoFileName`) MUST remain intact on disk,
            //    and the unreferenced candidate replacement file is cleaned up on next reconcileOrphanPhotos()!
            val activePhotoBeforeRollbackFault = replacedRow.photoFileName!!
            failAtSetTransactionSuccessful.set(true)
            var ambiguousRollbackThrew = false
            try {
                faultRepo.updateSpotting(
                    UpdateSpottingRequest(
                        spottingId = savedRow.id,
                        trainCatalogId = "ice_3neo",
                        notes = "must-roll-back",
                        spottedAtEpochMs = 1_700_000_400_000L,
                        photoUpdate = PhotoUpdate.Replace(jpegV1),
                    ),
                )
            } catch (_: IllegalStateException) {
                ambiguousRollbackThrew = true
            }
            assertTrue(ambiguousRollbackThrew)
            val afterRollbackRow = faultDb.spottingDao().getSpottingById(savedRow.id)!!
            assertEquals("fault-replaced", afterRollbackRow.notes)
            assertEquals(activePhotoBeforeRollbackFault, afterRollbackRow.photoFileName)
            assertEquals(PhotoReadResult.Found(jpegV2), faultStore.readPhoto(activePhotoBeforeRollbackFault))

            val cleanupAfterRollbackFault = faultRepo.reconcileOrphanPhotos()
            assertEquals(1, cleanupAfterRollbackFault.deletedOrphanPhotos.size)
            assertFalse(activePhotoBeforeRollbackFault in cleanupAfterRollbackFault.deletedOrphanPhotos)
            assertEquals(PhotoReadResult.Found(jpegV2), faultStore.readPhoto(activePhotoBeforeRollbackFault))
        } finally {
            faultDb.close()
        }
    }

    private class PostCommitCancellingDispatcher(
        private val delegate: CoroutineDispatcher,
        private val hasDbCommitted: () -> Boolean,
    ) : CoroutineDispatcher() {
        @Volatile
        var jobToCancelOnPostCommitResume: Job? = null
        val triggered = AtomicBoolean(false)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            val target = jobToCancelOnPostCommitResume
            if (target != null && hasDbCommitted() && triggered.compareAndSet(false, true)) {
                target.cancel(CancellationException("Deterministic post-commit cancellation before caller resumes"))
            }
            delegate.dispatch(context, block)
        }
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
