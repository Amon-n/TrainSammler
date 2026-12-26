package de.amon.trainsammler.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.BingoCellEntity
import de.amon.trainsammler.data.local.entity.BingoGameEntity
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.local.entity.TrainEntity
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.TrainCatalogDto
import java.io.File
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
class DatabaseAndSeederTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var database: TrainSammlerDatabase
    private lateinit var seeder: CatalogDataSeeder
    private lateinit var catalog: TrainCatalogDto

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = TrainSammlerDatabase.buildInMemory(context)
        seeder = CatalogDataSeeder(database)
        catalog = loadTrainCatalogFromShared()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun databaseInit_createsExpectedTablesAndEnablesForeignKeys() = runTest {
        val db = database.openHelper.readableDatabase
        val tables = mutableSetOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            while (cursor.moveToNext()) {
                tables.add(cursor.getString(0))
            }
        }
        assertTrue(tables.containsAll(setOf("trains", "spottings", "bingo_games", "bingo_cells")))

        val fkEnabled = db.query("PRAGMA foreign_keys").use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 1
        }
        assertTrue("Foreign keys must be enabled", fkEnabled)
    }

    @Test
    fun seeder_isIdempotentAndNeverSeedsLegacyWithoutSpottings() = runTest {
        val first = seeder.seed(catalog)
        assertEquals(50, first.insertedCount)
        assertFalse(first.legacyPlaceholderPresent)
        assertEquals(50, database.trainDao().getAllTrains().size)
        assertNull(database.trainDao().getTrainById(SharedResourceLoader.CANONICAL_LEGACY_ID))

        val spotId = UUID.randomUUID().toString().lowercase()
        database.spottingDao().insert(
            SpottingEntity(
                id = spotId,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_700_000_000_000L,
                tzNumber = "8012",
                latitude = 50.107,
                longitude = 8.663,
                stationOrLocationName = "Frankfurt Hbf",
                notes = "Erstfund",
                photoFileName = "$spotId.jpg",
                isPendingIdentification = false,
            ),
        )
        database.trainDao().setCustomCover("ice_3neo", spotId)

        // Mutated catalog field must update, while custom cover and spottings remain intact.
        val updatedCatalog = catalog.copy(
            trains = catalog.trains.map { entry ->
                if (entry.catalogId == "ice_3neo") entry.copy(commercialName = "ICE 3neo Aktualisiert") else entry
            },
        )
        val second = seeder.seed(updatedCatalog)
        assertEquals(0, second.insertedCount)
        assertEquals(1, second.updatedCount)
        assertFalse(second.legacyPlaceholderPresent)

        val ice3neo = database.trainDao().getTrainById("ice_3neo")!!
        assertEquals("ICE 3neo Aktualisiert", ice3neo.commercialName)
        assertEquals(spotId, ice3neo.customCoverSpottingId)
        assertEquals(1, database.spottingDao().getAllSpottings().size)

        // Unchanged re-seed must perform 0 inserts and 0 row updates.
        val third = seeder.seed(updatedCatalog)
        assertEquals(0, third.insertedCount)
        assertEquals(0, third.updatedCount)
        assertFalse(third.legacyPlaceholderPresent)
    }

    @Test
    fun seeder_preservesLegacyPlaceholderOnlyWhenReferencedBySpottings() = runTest {
        seeder.seed(catalog)
        val legacyId = SharedResourceLoader.CANONICAL_LEGACY_ID

        database.withTransaction {
            seeder.ensureLegacyPlaceholderInCurrentTransaction(catalog.legacyPlaceholder)
            database.spottingDao().insert(
                SpottingEntity(
                    id = UUID.randomUUID().toString().lowercase(),
                    trainCatalogId = legacyId,
                    spottedAtEpochMs = 1_700_000_000_000L,
                    tzNumber = null,
                    latitude = null,
                    longitude = null,
                    stationOrLocationName = "Stuttgart Hbf",
                    notes = null,
                    photoFileName = null,
                    isPendingIdentification = false,
                ),
            )
        }

        val withLegacy = seeder.seed(catalog)
        assertTrue(withLegacy.legacyPlaceholderPresent)
        assertNotNull(database.trainDao().getTrainById(legacyId))

        // Removing the last legacy spotting allows seeder to drop the empty placeholder.
        val legacySpot = database.spottingDao().getSpottingsForTrain(legacyId).single()
        database.spottingDao().deleteById(legacySpot.id)

        val withoutLegacy = seeder.seed(catalog)
        assertFalse(withoutLegacy.legacyPlaceholderPresent)
        assertNull(database.trainDao().getTrainById(legacyId))
    }

    @Test
    fun restartPersistence_survivesCloseAndReopenOnFileBackedDb() = runTest {
        val dbFile: File = tempFolder.newFile("restart-test.db")
        val spotId = UUID.randomUUID().toString().lowercase()
        val gameId = UUID.randomUUID().toString().lowercase()
        val cellId = UUID.randomUUID().toString().lowercase()

        val firstDb = TrainSammlerDatabase.buildAtFile(context, dbFile)
        try {
            CatalogDataSeeder(firstDb).seed(catalog)
            firstDb.spottingDao().insert(
                SpottingEntity(
                    id = spotId,
                    trainCatalogId = "ice_4",
                    spottedAtEpochMs = 1_700_000_123_000L,
                    tzNumber = "9001",
                    latitude = 48.140,
                    longitude = 11.558,
                    stationOrLocationName = "München Hbf",
                    notes = "Persisted",
                    photoFileName = "$spotId.jpg",
                    isPendingIdentification = false,
                ),
            )
            firstDb.trainDao().setCustomCover("ice_4", spotId)
            firstDb.bingoDao().upsertGameWithCells(
                BingoGameEntity(
                    id = gameId,
                    startedAtEpochMs = 1_700_000_200_000L,
                    completedAtEpochMs = null,
                    gridSize = 3,
                    travelTitle = "ICE 100",
                    isBingoAchieved = false,
                    isArchived = false,
                ),
                listOf(
                    BingoCellEntity(
                        id = cellId,
                        gameId = gameId,
                        positionIndex = 0,
                        catalogId = "incident_1",
                        text = "Durchsage",
                        rule = "Regel",
                        iconKey = "announcement",
                        iconName = "speaker.wave.2",
                        rarityRaw = "common",
                        category = "Ansage",
                        isChecked = true,
                        isJoker = false,
                        didCelebrateRare = false,
                        likelihoodPercent = 65,
                    ),
                ),
            )
        } finally {
            firstDb.close()
        }

        val reopenedDb = TrainSammlerDatabase.buildAtFile(context, dbFile)
        try {
            assertEquals(50, reopenedDb.trainDao().getAllTrains().size)
            assertEquals(spotId, reopenedDb.trainDao().getTrainById("ice_4")?.customCoverSpottingId)
            val loadedSpot = reopenedDb.spottingDao().getSpottingById(spotId)
            assertNotNull(loadedSpot)
            assertEquals("9001", loadedSpot?.tzNumber)
            val loadedGame = reopenedDb.bingoDao().getActiveGame()
            assertNotNull(loadedGame)
            assertEquals("ICE 100", loadedGame?.game?.travelTitle)
            assertEquals(1, loadedGame?.cells?.size)
            assertEquals(cellId, loadedGame?.cells?.single()?.id)
        } finally {
            reopenedDb.close()
        }
    }

    @Test
    fun transactionRollback_leavesDatabaseUnchangedOnFailure() = runTest {
        seeder.seed(catalog)
        val spotId = UUID.randomUUID().toString().lowercase()

        var thrown = false
        try {
            database.withTransaction {
                database.spottingDao().insert(
                    SpottingEntity(
                        id = spotId,
                        trainCatalogId = "ice_3",
                        spottedAtEpochMs = 1_700_000_000_000L,
                        tzNumber = "301",
                        latitude = null,
                        longitude = null,
                        stationOrLocationName = "Köln Hbf",
                        notes = null,
                        photoFileName = null,
                        isPendingIdentification = false,
                    ),
                )
                database.trainDao().setCustomCover("ice_3", spotId)
                throw IllegalStateException("Simulated abort")
            }
        } catch (_: IllegalStateException) {
            thrown = true
        }

        assertTrue(thrown)
        assertNull(database.spottingDao().getSpottingById(spotId))
        assertNull(database.trainDao().getTrainById("ice_3")?.customCoverSpottingId)
    }

    @Test
    fun foreignKeysAndUniqueIndex_areEnforced() = runTest {
        seeder.seed(catalog)
        val spotId = UUID.randomUUID().toString().lowercase()
        database.spottingDao().insert(
            SpottingEntity(
                id = spotId,
                trainCatalogId = "ice_1",
                spottedAtEpochMs = 1_700_000_000_000L,
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = null,
                notes = null,
                photoFileName = null,
                isPendingIdentification = false,
            ),
        )
        // Deleting parent train sets FK to NULL (ON DELETE SET_NULL).
        database.trainDao().deleteById("ice_1")
        assertNull(database.spottingDao().getSpottingById(spotId)?.trainCatalogId)

        // Unique (game_id, position_index) constraint on bingo_cells.
        val gameId = UUID.randomUUID().toString().lowercase()
        database.bingoDao().insertGame(
            BingoGameEntity(
                id = gameId,
                startedAtEpochMs = 1_700_000_000_000L,
                completedAtEpochMs = null,
                gridSize = 3,
                travelTitle = null,
                isBingoAchieved = false,
                isArchived = false,
            ),
        )
        val cellA = BingoCellEntity(
            id = UUID.randomUUID().toString().lowercase(),
            gameId = gameId,
            positionIndex = 0,
            catalogId = "a",
            text = "A",
            rule = null,
            iconKey = "train",
            iconName = "tram",
            rarityRaw = "everyday",
            category = "Zug",
            isChecked = false,
            isJoker = false,
            didCelebrateRare = false,
            likelihoodPercent = 80,
        )
        database.bingoDao().insertCells(listOf(cellA))

        var duplicateFailed = false
        try {
            database.bingoDao().insertCells(
                listOf(cellA.copy(id = UUID.randomUUID().toString().lowercase(), catalogId = "b")),
            )
        } catch (_: SQLiteConstraintException) {
            duplicateFailed = true
        }
        assertTrue("Duplicate (game_id, position_index) must fail", duplicateFailed)

        // Deleting parent game cascades to cells.
        database.bingoDao().deleteGameById(gameId)
        assertNull(database.bingoDao().getGameById(gameId))
    }

    @Test
    fun largeCollectionAndConcurrentWrites_remainConsistent() = runTest {
        seeder.seed(catalog)
        val trainIds = catalog.trains.map { it.catalogId }
        val total = 550

        coroutineScope {
            (0 until total).map { idx ->
                async {
                    val id = UUID.randomUUID().toString().lowercase()
                    database.spottingDao().insert(
                        SpottingEntity(
                            id = id,
                            trainCatalogId = if (idx % 10 == 0) null else trainIds[idx % trainIds.size],
                            spottedAtEpochMs = 1_700_000_000_000L + idx * 1000L,
                            tzNumber = "TZ ${1000 + idx}",
                            latitude = 50.0 + (idx % 5) * 0.1,
                            longitude = 8.0 + (idx % 5) * 0.1,
                            stationOrLocationName = "Bahnhof $idx",
                            notes = "Notiz $idx",
                            photoFileName = null,
                            isPendingIdentification = (idx % 10 == 0),
                        ),
                    )
                }
            }.awaitAll()
        }

        val all = database.spottingDao().getAllSpottings()
        assertEquals(total, all.size)
        assertEquals(total, all.map { it.id }.toSet().size)
        assertEquals(all.sortedBy { it.spottedAtEpochMs }, all)

        // Repeated idempotent seed under existing large collection preserves all rows.
        seeder.seed(catalog)
        assertEquals(total, database.spottingDao().getAllSpottings().size)
        assertEquals(50, database.trainDao().getAllTrains().size)
    }

    private fun loadTrainCatalogFromShared(): TrainCatalogDto {
        val sharedRoot = File(
            System.getProperty("trainsammler.sharedRepoDir")
                ?: error("System property trainsammler.sharedRepoDir missing"),
        )
        val json = Json {
            ignoreUnknownKeys = false
            isLenient = false
            explicitNulls = false
        }
        return json.decodeFromString(sharedRoot.resolve("catalog/trains.json").readText())
    }
}
