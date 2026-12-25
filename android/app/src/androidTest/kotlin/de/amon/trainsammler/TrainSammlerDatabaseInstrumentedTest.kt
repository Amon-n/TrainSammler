package de.amon.trainsammler

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.repository.SpottingRepository
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.AndroidAssetSource
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.data.storage.PhotoReadResult
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PhotoUpdate
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import java.io.File
import java.util.Base64
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Echter Android-Instrumentierungstest für [TrainSammlerDatabase], [CatalogDataSeeder],
 * [PhotoFileStore] und [SpottingRepository] auf Gerät oder Emulator.
 *
 * Hinweis: Wird auf dem 8-GB-RAM-Entwicklungsrechner ohne gestarteten Emulator bewusst nicht
 * lokal ausgeführt (Verifikation erfolgt lokal über Robolectric-Unit-Tests auf echtem SQLite).
 */
@RunWith(AndroidJUnit4::class)
class TrainSammlerDatabaseInstrumentedTest {
    private lateinit var context: Context
    private lateinit var testRootDir: File
    private lateinit var dbFile: File
    private lateinit var database: TrainSammlerDatabase
    private lateinit var photoFileStore: PhotoFileStore
    private lateinit var seeder: CatalogDataSeeder
    private lateinit var repository: SpottingRepository
    private lateinit var resourceLoader: SharedResourceLoader

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testRootDir = File(context.cacheDir, "trainsammler_instrumented_${System.nanoTime()}").apply {
            mkdirs()
        }
        dbFile = File(testRootDir, "trainsammler_test.db")
        database = TrainSammlerDatabase.buildAtFile(context, dbFile)
        photoFileStore = PhotoFileStore(baseFilesDir = testRootDir)
        seeder = CatalogDataSeeder(database)
        resourceLoader = SharedResourceLoader(AndroidAssetSource(context.assets))
        repository = SpottingRepository(
            database = database,
            seeder = seeder,
            photoFileStore = photoFileStore,
            trainCatalogProvider = { resourceLoader.loadTrainCatalog() },
            gamificationRulesProvider = { resourceLoader.loadGamificationRules() },
        )
    }

    @After
    fun tearDown() {
        if (::database.isInitialized && database.isOpen) {
            database.close()
        }
        if (::testRootDir.isInitialized && testRootDir.exists()) {
            testRootDir.deleteRecursively()
        }
    }

    @Test
    fun databaseInitAndIdempotentSeeding() = runTest {
        val catalog = resourceLoader.loadTrainCatalog()
        val first = seeder.seed(catalog)
        assertEquals(catalog.trains.size, first.insertedCount)
        assertFalse(first.legacyPlaceholderPresent)

        val initialTrains = database.trainDao().getAllTrains()
        assertEquals(50, initialTrains.size)
        assertTrue(initialTrains.none { it.catalogId == SharedResourceLoader.CANONICAL_LEGACY_ID })

        val saved = repository.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_780_308_000_000L,
                tzNumber = "Tz 8012",
                stationOrLocationName = "Köln Hbf",
                photoBytes = minimalValidJpegBytes(),
            ),
        )
        repository.setCustomCover("ice_3neo", saved.spotting.id)

        // Zweites Seeding muss idempotent sein und custom_cover_spotting_id bewahren.
        val second = seeder.seed(catalog)
        assertEquals(0, second.insertedCount)
        assertFalse(second.legacyPlaceholderPresent)
        val iceAfterReseed = database.trainDao().getTrainById("ice_3neo")
        assertNotNull(iceAfterReseed)
        assertEquals(saved.spotting.id, iceAfterReseed?.customCoverSpottingId)
    }

    @Test
    fun spottingCrudAndCustomCoverFallback() = runTest {
        repository.ensureSeeded()
        val photoBytes = minimalValidJpegBytes()

        val first = repository.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_4",
                spottedAtEpochMs = 1_780_308_000_000L,
                tzNumber = "Tz 9001",
                stationOrLocationName = "Berlin Hbf",
                photoBytes = photoBytes,
            ),
        )
        val firstFileName = first.spotting.photoFileName
        assertNotNull(firstFileName)
        assertTrue(photoFileStore.readPhoto(firstFileName!!) is PhotoReadResult.Found)

        repository.setCustomCover("ice_4", first.spotting.id)
        assertEquals(first.spotting.id, database.trainDao().getTrainById("ice_4")?.customCoverSpottingId)

        // Entfernen des Fotos muss das Custom-Cover zurücksetzen und die Datei löschen.
        repository.updateSpotting(
            UpdateSpottingRequest(
                spottingId = first.spotting.id,
                trainCatalogId = "ice_4",
                stationOrLocationName = "Berlin Hbf",
                tzNumber = "Tz 9001",
                notes = "Foto entfernt",
                spottedAtEpochMs = first.spotting.spottedAtEpochMs,
                photoUpdate = PhotoUpdate.Remove,
            ),
        )
        assertNull(database.trainDao().getTrainById("ice_4")?.customCoverSpottingId)
        assertEquals(PhotoReadResult.Missing, photoFileStore.readPhoto(firstFileName))

        // Zweite Sichtung als Cover setzen und löschen -> Cover-Fallback & Dateilöschung.
        val second = repository.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_4",
                spottedAtEpochMs = 1_780_308_060_000L,
                tzNumber = "Tz 9002",
                stationOrLocationName = "Hamburg Hbf",
                photoBytes = photoBytes,
            ),
        )
        val secondFileName = second.spotting.photoFileName!!
        repository.setCustomCover("ice_4", second.spotting.id)
        assertEquals(second.spotting.id, database.trainDao().getTrainById("ice_4")?.customCoverSpottingId)

        repository.deleteSpotting(second.spotting.id)
        assertNull(database.trainDao().getTrainById("ice_4")?.customCoverSpottingId)
        assertEquals(PhotoReadResult.Missing, photoFileStore.readPhoto(secondFileName))
        assertEquals(1, database.spottingDao().getAllSpottings().size)
    }

    @Test
    fun legacy423430CleanupAndRestartPersistence() = runTest {
        val catalog = resourceLoader.loadTrainCatalog()
        seeder.seed(catalog)

        // Zwei Legacy-Sichtungen + Platzhalter anlegen.
        database.withTransaction {
            seeder.ensureLegacyPlaceholderInCurrentTransaction(catalog.legacyPlaceholder)
        }
        val spot1Id = "10000000-0000-0000-0000-000000000101"
        val spot2Id = "10000000-0000-0000-0000-000000000102"
        database.spottingDao().insert(
            SpottingEntity(
                id = spot1Id,
                trainCatalogId = SharedResourceLoader.CANONICAL_LEGACY_ID,
                spottedAtEpochMs = 1_777_636_800_000L,
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "München Hbf",
                notes = null,
                photoFileName = null,
                isPendingIdentification = false,
            ),
        )
        database.spottingDao().insert(
            SpottingEntity(
                id = spot2Id,
                trainCatalogId = SharedResourceLoader.CANONICAL_LEGACY_ID,
                spottedAtEpochMs = 1_777_640_400_000L,
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "Stuttgart Hbf",
                notes = null,
                photoFileName = null,
                isPendingIdentification = false,
            ),
        )

        // 1. Klärung: Legacy bleibt erhalten mit 1 Sichtung.
        repository.identifySpotting(
            IdentifySpottingRequest(
                spottingId = spot1Id,
                targetTrainCatalogId = "s_bahn_br423",
            ),
        )
        assertNotNull(database.trainDao().getTrainById(SharedResourceLoader.CANONICAL_LEGACY_ID))
        assertEquals(1, database.spottingDao().countSpottingsForTrain(SharedResourceLoader.CANONICAL_LEGACY_ID))
        assertEquals(1, database.spottingDao().countSpottingsForTrain("s_bahn_br423"))

        // Datenbank schließen & neu öffnen (simuliert App-Neustart).
        database.close()
        database = TrainSammlerDatabase.buildAtFile(context, dbFile)
        seeder = CatalogDataSeeder(database)
        repository = SpottingRepository(
            database = database,
            seeder = seeder,
            photoFileStore = photoFileStore,
            trainCatalogProvider = { resourceLoader.loadTrainCatalog() },
            gamificationRulesProvider = { resourceLoader.loadGamificationRules() },
        )

        assertNotNull(database.trainDao().getTrainById(SharedResourceLoader.CANONICAL_LEGACY_ID))
        assertEquals(1, database.spottingDao().countSpottingsForTrain("s_bahn_br423"))
        assertEquals(1, database.spottingDao().countSpottingsForTrain(SharedResourceLoader.CANONICAL_LEGACY_ID))

        // 2. Klärung: Legacy-Platzhalter muss automatisch entfernt werden.
        repository.identifySpotting(
            IdentifySpottingRequest(
                spottingId = spot2Id,
                targetTrainCatalogId = "s_bahn_br430",
            ),
        )
        assertNull(database.trainDao().getTrainById(SharedResourceLoader.CANONICAL_LEGACY_ID))
        assertEquals(1, database.spottingDao().countSpottingsForTrain("s_bahn_br423"))
        assertEquals(1, database.spottingDao().countSpottingsForTrain("s_bahn_br430"))
        assertEquals(50, database.trainDao().getAllTrains().size)
    }

    private fun minimalValidJpegBytes(): ByteArray = Base64.getDecoder().decode(
        "/9j/4AAQSkZJRgABAQAASABIAAD/4QBMRXhpZgAATU0AKgAAAAgAAYdpAAQAAAABAAAAGgAAAAAAA6ABAAMAAAABAAEAAKAC" +
            "AAQAAAABAAAAAqADAAQAAAABAAAAAgAAAAD/7QA4UGhvdG9zaG9wIDMuMAA4QklNBAQAAAAAAAA4QklNBCUAAAAAABDU" +
            "HYzZjwCyBOmACZjs+EJ+/8AAEQgAAgACAwEiAAIRAQMRAf/EAB8AAAEFAQEBAQEBAAAAAAAAAAABAgMEBQYHCAkKC//E" +
            "ALUQAAIBAwMCBAMFBQQEAAABfQECAwAEEQUSITFBBhNRYQcicRQygZGhCCNCscEVUtHwJDNicoIJChYXGBkaJSYnKCkq" +
            "NDU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6g4SFhoeIiYqSk5SVlpeYmZqio6Slpqeoqaqys7S1" +
            "tre4ubrCw8TFxsfIycrS09TV1tfY2drh4uPk5ebn6Onq8fLz9PX29/j5+v/EAB8BAAMBAQEBAQEBAQEAAAAAAAABAgME" +
            "BQYHCAkKC//EALURAAIBAgQEAwQHBQQEAAECdwABAgMRBAUhMQYSQVEHYXETIjKBCBRCkaGxwQkjM1LwFWJy0QoWJDTh" +
            "JfEXGBkaJicoKSo1Njc4OTpDREVGR0hJSlNUVVZXWFlaY2RlZmdoaWpzdHV2d3h5eoKDhIWGh4iJipKTlJWWl5iZmqKj" +
            "pKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uLj5OXm5+jp6vLz9PX29/j5+v/bAEMABgYGBgYGCgYGCg4K" +
            "CgoOEg4ODg4SFxISEhISFxwXFxcXFxccHBwcHBwcHCIiIiIiIicnJycnLCwsLCwsLCwsLP/bAEMBBwcHCwoLEwoKEy4f" +
            "Gh8uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLv/dAAQAAf/aAAwDAQACEQMR" +
            "AD8A82ooor54/oQ//9k=",
    )
}
