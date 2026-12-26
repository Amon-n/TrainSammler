package de.amon.trainsammler.golden

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.repository.SpottingRepository
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.ValidatedSharedBundle
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.PhotoUpdate
import de.amon.trainsammler.domain.spotting.SpottingError
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifiziert die gemeinsamen Golden Test Fixtures G01–G11 gegen den produktiven Kotlin-Code
 * inklusive echter Room-SQLite-Persistenz (via Robolectric) für G05, G06, G07 und G08.
 * Alle erwarteten Werte werden dynamisch aus den JSON-Dateien unter `shared/fixtures/` geladen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoldenFixturesG01ToG11Test {
    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var bundle: ValidatedSharedBundle
    private lateinit var catalogSnapshot: CatalogSnapshot
    private lateinit var database: TrainSammlerDatabase
    private lateinit var photoFileStore: PhotoFileStore
    private lateinit var seeder: CatalogDataSeeder
    private lateinit var spottingRepository: SpottingRepository

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "golden_g01_g11_${System.nanoTime()}").apply { mkdirs() }
        bundle = GoldenFixtureSupport.loadSharedBundle()
        val loader = SharedResourceLoader(FileSystemSharedAssetSource(GoldenFixtureSupport.generatedAssetsRoot()))
        catalogSnapshot = SharedCatalogRepository(loader = loader, bundleProvider = { bundle }).loadCatalogSnapshot()

        database = TrainSammlerDatabase.buildInMemory(context)
        photoFileStore = PhotoFileStore(baseFilesDir = tempDir)
        seeder = CatalogDataSeeder(database)
        spottingRepository = SpottingRepository(
            database = database,
            seeder = seeder,
            photoFileStore = photoFileStore,
            trainCatalogProvider = { bundle.trainCatalog },
            gamificationRulesProvider = { bundle.gamificationRules },
        )
        spottingRepository.ensureSeeded()
    }

    @After
    fun tearDown() {
        if (::database.isInitialized && database.isOpen) {
            database.close()
        }
        if (::tempDir.isInitialized && tempDir.exists()) {
            tempDir.deleteRecursively()
        }
    }

    private fun rarityByCatalogId(trainStates: List<PersistedTrainState> = emptyList()): Map<String, RarityTier> =
        buildMap {
            catalogSnapshot.trains.forEach { put(it.catalogId, it.rarity) }
            trainStates.forEach { putIfAbsent(it.catalogId, it.rarity) }
        }

    // MARK: - G01: First Catch & Tz Bonus

    @Serializable
    private data class G01Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class SpottingInput(
            val id: String,
            val spottedAt: String,
            val tzNumber: String? = null,
            val stationOrLocationName: String? = null,
        )

        @Serializable
        data class Input(
            val trainCatalogID: String,
            val rarity: String,
            val basePoints: Int,
            val existingSpottings: List<SpottingInput>,
            val newSpotting: SpottingInput,
        )

        @Serializable
        data class Expected(
            val normalizedTz: String,
            val isFirstCatch: Boolean,
            val isNewTzUnit: Boolean,
            val earnedPoints: Int,
            val spottingScore: Int,
            val uniqueTzCount: Int,
            val uniqueTrainsSpotted: Int,
            val totalSpottings: Int,
            val userRank: String,
            val level: Int,
        )
    }

    @Test
    fun g01FirstCatchAndTzBonus() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G01Fixture>(
            "shared/fixtures/gamification/g01_first_catch_tz_bonus.json",
        )
        assertEquals("G01", fixture.fixtureId)
        assertTrue(fixture.input.existingSpottings.isEmpty())

        val train = catalogSnapshot.trains.first { it.catalogId == fixture.input.trainCatalogID }
        assertEquals(RarityTier.fromJsonValue(fixture.input.rarity), train.rarity)
        assertEquals(
            fixture.input.basePoints,
            SpottingXpCalculator.basePointsFor(train.rarity, bundle.gamificationRules.spotting.rarityPoints),
        )

        val normalizedTz = TzNormalizer.normalize(fixture.input.newSpotting.tzNumber)
        assertEquals(fixture.expected.normalizedTz, normalizedTz)

        val reward = SpottingXpCalculator.calculateRewardForCandidate(
            rarity = train.rarity,
            tzNumber = fixture.input.newSpotting.tzNumber,
            existingSpottingsForTrain = emptyList(),
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.isFirstCatch, reward.isFirstCatch)
        assertEquals(fixture.expected.isNewTzUnit, reward.isNewTzUnit)
        assertEquals(fixture.expected.earnedPoints, reward.earnedPoints)

        val spot = SpottingRecord(
            id = GoldenFixtureSupport.normalizeUuid(fixture.input.newSpotting.id),
            trainCatalogId = train.catalogId,
            spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(fixture.input.newSpotting.spottedAt),
            tzNumber = fixture.input.newSpotting.tzNumber,
            stationOrLocationName = fixture.input.newSpotting.stationOrLocationName,
            isPendingIdentification = false,
        )
        val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = listOf(spot),
            rarityByCatalogId = rarityByCatalogId(),
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.earnedPoints, pointsMap[spot.id])

        val stats = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = listOf(spot),
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.spottingScore, stats.spottingScore)
        assertEquals(fixture.expected.uniqueTzCount, stats.uniqueTzCount)
        assertEquals(fixture.expected.uniqueTrainsSpotted, stats.uniqueTrainsSpotted)
        assertEquals(fixture.expected.totalSpottings, stats.totalSpottings)
        assertEquals(fixture.expected.userRank, stats.userRank.id)
        assertEquals(fixture.expected.level, stats.level)
    }

    // MARK: - G02: Repeat Catch & Tz Normalization

    @Serializable
    private data class G02Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class SpottingInput(val id: String, val spottedAt: String, val tzNumber: String? = null)

        @Serializable
        data class Input(
            val trainCatalogID: String,
            val rarity: String,
            val basePoints: Int,
            val spottings: List<SpottingInput>,
        )

        @Serializable
        data class PerSpotting(
            val id: String,
            val normalizedTz: String,
            val isFirstCatch: Boolean,
            val isNewTzUnit: Boolean,
            val earnedPoints: Int,
        )

        @Serializable
        data class Expected(
            val perSpotting: List<PerSpotting>,
            val spottingScore: Int,
            val uniqueTzCount: Int,
            val uniqueTrainsSpotted: Int,
            val totalSpottings: Int,
            val userRank: String,
            val level: Int,
        )
    }

    @Test
    fun g02RepeatAndTzNormalization() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G02Fixture>(
            "shared/fixtures/gamification/g02_repeat_and_tz_normalization.json",
        )
        assertEquals("G02", fixture.fixtureId)

        val train = catalogSnapshot.trains.first { it.catalogId == fixture.input.trainCatalogID }
        assertEquals(RarityTier.fromJsonValue(fixture.input.rarity), train.rarity)
        assertEquals(
            fixture.input.basePoints,
            SpottingXpCalculator.basePointsFor(train.rarity, bundle.gamificationRules.spotting.rarityPoints),
        )

        val created = mutableListOf<SpottingRecord>()
        fixture.input.spottings.zip(fixture.expected.perSpotting).forEach { (inputSpot, expectedSpot) ->
            assertEquals(inputSpot.id, expectedSpot.id)
            assertEquals(expectedSpot.normalizedTz, TzNormalizer.normalize(inputSpot.tzNumber))

            val reward = SpottingXpCalculator.calculateRewardForCandidate(
                rarity = train.rarity,
                tzNumber = inputSpot.tzNumber,
                existingSpottingsForTrain = created,
                rules = bundle.gamificationRules,
            )
            assertEquals(expectedSpot.isFirstCatch, reward.isFirstCatch)
            assertEquals(expectedSpot.isNewTzUnit, reward.isNewTzUnit)
            assertEquals(expectedSpot.earnedPoints, reward.earnedPoints)

            created += SpottingRecord(
                id = GoldenFixtureSupport.normalizeUuid(inputSpot.id),
                trainCatalogId = train.catalogId,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(inputSpot.spottedAt),
                tzNumber = inputSpot.tzNumber,
                isPendingIdentification = false,
            )
        }

        val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = created,
            rarityByCatalogId = rarityByCatalogId(),
            rules = bundle.gamificationRules,
        )
        fixture.expected.perSpotting.forEach { expectedSpot ->
            assertEquals(expectedSpot.earnedPoints, pointsMap[GoldenFixtureSupport.normalizeUuid(expectedSpot.id)])
        }

        val stats = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = created,
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.spottingScore, stats.spottingScore)
        assertEquals(fixture.expected.uniqueTzCount, stats.uniqueTzCount)
        assertEquals(fixture.expected.uniqueTrainsSpotted, stats.uniqueTrainsSpotted)
        assertEquals(fixture.expected.totalSpottings, stats.totalSpottings)
        assertEquals(fixture.expected.userRank, stats.userRank.id)
        assertEquals(fixture.expected.level, stats.level)
    }

    // MARK: - G03: Same-Timestamp Tie-Break

    @Serializable
    private data class G03Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class SpottingInput(val id: String, val spottedAt: String, val tzNumber: String? = null)

        @Serializable
        data class Input(
            val trainCatalogID: String,
            val rarity: String,
            val basePoints: Int,
            val spottingsUnsorted: List<SpottingInput>,
        )

        @Serializable
        data class PerSpotting(
            val id: String,
            val isFirstCatch: Boolean,
            val isNewTzUnit: Boolean,
            val earnedPoints: Int,
        )

        @Serializable
        data class Expected(
            val sortedOrderIDsCaseInsensitive: List<String>,
            val perSpotting: List<PerSpotting>,
            val spottingScore: Int,
            val uniqueTzCount: Int,
        )
    }

    @Test
    fun g03SameTimestampTieBreakCaseInsensitive() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G03Fixture>(
            "shared/fixtures/gamification/g03_same_timestamp_tiebreak.json",
        )
        assertEquals("G03", fixture.fixtureId)

        // Absichtlich Roh-Strings mit gemischter Groß-/Kleinschreibung (...000F vs ...000a) übergeben.
        val unsorted = fixture.input.spottingsUnsorted.map { s ->
            SpottingRecord(
                id = s.id,
                trainCatalogId = fixture.input.trainCatalogID,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(s.spottedAt),
                tzNumber = s.tzNumber,
                isPendingIdentification = false,
            )
        }

        val sorted = unsorted.sortedWith(SpottingXpCalculator.DETERMINISTIC_SPOTTING_COMPARATOR)
        assertEquals(
            fixture.expected.sortedOrderIDsCaseInsensitive.map { GoldenFixtureSupport.normalizeUuid(it) },
            sorted.map { GoldenFixtureSupport.normalizeUuid(it.id) },
        )

        val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = unsorted,
            rarityByCatalogId = rarityByCatalogId(),
            rules = bundle.gamificationRules,
        )
        fixture.expected.perSpotting.forEach { expectedItem ->
            val key = GoldenFixtureSupport.normalizeUuid(expectedItem.id)
            assertEquals("Tiebreak XP mismatch for ${expectedItem.id}", expectedItem.earnedPoints, pointsMap[key])
        }

        val stats = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = unsorted,
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.spottingScore, stats.spottingScore)
        assertEquals(fixture.expected.uniqueTzCount, stats.uniqueTzCount)
    }

    // MARK: - G04: Unidentified Spotting 0 XP

    @Serializable
    private data class G04Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class SpottingInput(
            val id: String,
            val spottedAt: String,
            val trainCatalogID: String? = null,
            val isPendingIdentification: Boolean,
            val latitude: Double? = null,
            val longitude: Double? = null,
            val stationOrLocationName: String? = null,
            val notes: String? = null,
            val hasPhoto: Boolean,
        )

        @Serializable
        data class Input(val spottings: List<SpottingInput>)

        @Serializable
        data class Expected(
            val isUnidentified: Boolean,
            val isLegacyUnlinked: Boolean,
            val pointsEarned: Int,
            val totalScore: Int,
            val spottingScore: Int,
            val totalSpottings: Int,
            val unidentifiedSpottingCount: Int,
            val uniqueTrainsSpotted: Int,
            val rarestSpotID: String? = null,
            val unlockedAchievementIDs: List<String>,
            val achievementValues: Map<String, Int>,
        )
    }

    @Test
    fun g04UnidentifiedSpottingZeroXP() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G04Fixture>(
            "shared/fixtures/gamification/g04_unidentified_zero_xp.json",
        )
        assertEquals("G04", fixture.fixtureId)

        val spots = fixture.input.spottings.map { s ->
            assertNull(s.trainCatalogID)
            assertTrue(s.isPendingIdentification)
            val normId = GoldenFixtureSupport.normalizeUuid(s.id)
            SpottingRecord(
                id = normId,
                trainCatalogId = null,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(s.spottedAt),
                latitude = s.latitude,
                longitude = s.longitude,
                stationOrLocationName = s.stationOrLocationName,
                notes = s.notes,
                photoFileName = if (s.hasPhoto) "$normId.jpg" else null,
                isPendingIdentification = s.isPendingIdentification,
            )
        }

        val single = spots.single()
        assertEquals(fixture.expected.isUnidentified, single.isUnidentified)
        assertEquals(fixture.expected.isLegacyUnlinked, single.isLegacyUnlinked)

        val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = spots,
            rarityByCatalogId = rarityByCatalogId(),
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.pointsEarned, pointsMap[single.id])

        val stats = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = spots,
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.totalScore, stats.totalScore)
        assertEquals(fixture.expected.spottingScore, stats.spottingScore)
        assertEquals(fixture.expected.totalSpottings, stats.totalSpottings)
        assertEquals(fixture.expected.unidentifiedSpottingCount, stats.unidentifiedSpottingCount)
        assertEquals(fixture.expected.uniqueTrainsSpotted, stats.uniqueTrainsSpotted)
        assertEquals(fixture.expected.rarestSpotID?.let { GoldenFixtureSupport.normalizeUuid(it) }, stats.rarestSpot?.id)
        assertEquals(fixture.expected.unlockedAchievementIDs, stats.achievements.filter { it.isUnlocked }.map { it.id })
        fixture.expected.achievementValues.forEach { (achId, expectedVal) ->
            assertEquals("Achievement $achId", expectedVal, stats.achievements.first { it.id == achId }.currentValue)
        }
    }

    // MARK: - G05: Delayed Identification (Room SQLite + PhotoFileStore)

    @Serializable
    private data class G05Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class Initial(
            val id: String,
            val spottedAt: String,
            val trainCatalogID: String? = null,
            val isPendingIdentification: Boolean,
            val latitude: Double? = null,
            val longitude: Double? = null,
            val stationOrLocationName: String? = null,
            val notes: String? = null,
            val hasPhoto: Boolean,
        )

        @Serializable
        data class Action(
            val targetCatalogID: String,
            val tzNumber: String? = null,
            val notes: String? = null,
            val stationOrLocationName: String? = null,
        )

        @Serializable
        data class Input(val initialSpotting: Initial, val identifyAction: Action)

        @Serializable
        data class Reward(val isFirstCatch: Boolean, val isNewTzUnit: Boolean, val earnedPoints: Int)

        @Serializable
        data class Resulting(
            val id: String,
            val trainCatalogID: String,
            val isPendingIdentification: Boolean,
            val isUnidentified: Boolean,
            val spottedAt: String,
            val latitude: Double? = null,
            val longitude: Double? = null,
            val stationOrLocationName: String? = null,
            val notes: String? = null,
            val tzNumber: String? = null,
            val hasPhoto: Boolean,
            val pointsEarned: Int,
        )

        @Serializable
        data class StatsAfter(
            val totalScore: Int,
            val totalSpottings: Int,
            val unidentifiedSpottingCount: Int,
            val rarestSpotID: String? = null,
            val achievementValues: Map<String, Int>,
        )

        @Serializable
        data class Expected(
            val identifyReward: Reward,
            val resultingSpotting: Resulting,
            val statsAfter: StatsAfter,
            val secondIdentifyError: String,
        )
    }

    @Test
    fun g05DelayedIdentificationPreservesMetadataAndAwardsXP() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G05Fixture>(
            "shared/fixtures/gamification/g05_delayed_identification.json",
        )
        assertEquals("G05", fixture.fixtureId)

        val init = fixture.input.initialSpotting
        val normId = GoldenFixtureSupport.normalizeUuid(init.id)
        val photoFileName = if (init.hasPhoto) {
            val name = photoFileStore.photoFileNameForSpotting(normId)
            photoFileStore.writePhotoAtomic(name, GoldenFixtureSupport.minimalValidJpegBytes())
            name
        } else {
            null
        }
        database.spottingDao().insert(
            SpottingEntity(
                id = normId,
                trainCatalogId = init.trainCatalogID,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(init.spottedAt),
                tzNumber = null,
                latitude = init.latitude,
                longitude = init.longitude,
                stationOrLocationName = init.stationOrLocationName,
                notes = init.notes,
                photoFileName = photoFileName,
                isPendingIdentification = init.isPendingIdentification,
            ),
        )

        val reward = spottingRepository.identifySpotting(
            IdentifySpottingRequest(
                spottingId = init.id,
                targetTrainCatalogId = fixture.input.identifyAction.targetCatalogID,
                tzNumber = fixture.input.identifyAction.tzNumber,
                notes = fixture.input.identifyAction.notes,
                stationOrLocationName = fixture.input.identifyAction.stationOrLocationName,
            ),
        )
        assertEquals(fixture.expected.identifyReward.isFirstCatch, reward.isFirstCatch)
        assertEquals(fixture.expected.identifyReward.isNewTzUnit, reward.isNewTzUnit)
        assertEquals(fixture.expected.identifyReward.earnedPoints, reward.earnedPoints)

        val allSpottings = spottingRepository.observeAllSpottings().first()
        val trainStates = spottingRepository.observeTrainStates().first()
        val spot = allSpottings.single()
        val res = fixture.expected.resultingSpotting
        assertEquals(GoldenFixtureSupport.normalizeUuid(res.id), spot.id)
        assertEquals(res.trainCatalogID, spot.trainCatalogId)
        assertEquals(res.isPendingIdentification, spot.isPendingIdentification)
        assertEquals(res.isUnidentified, spot.isUnidentified)
        assertEquals(GoldenFixtureSupport.parseIso8601EpochMs(res.spottedAt), spot.spottedAtEpochMs)
        assertEquals(res.latitude, spot.latitude)
        assertEquals(res.longitude, spot.longitude)
        assertEquals(res.stationOrLocationName, spot.stationOrLocationName)
        assertEquals(res.notes, spot.notes)
        assertEquals(res.tzNumber, spot.tzNumber)
        assertEquals(res.hasPhoto, spot.hasPhoto)

        val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = allSpottings,
            rarityByCatalogId = rarityByCatalogId(trainStates),
            rules = bundle.gamificationRules,
        )
        assertEquals(res.pointsEarned, pointsMap[spot.id])

        val stats = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = allSpottings,
            rules = bundle.gamificationRules,
            trainStates = trainStates,
        )
        assertEquals(fixture.expected.statsAfter.totalScore, stats.totalScore)
        assertEquals(fixture.expected.statsAfter.totalSpottings, stats.totalSpottings)
        assertEquals(fixture.expected.statsAfter.unidentifiedSpottingCount, stats.unidentifiedSpottingCount)
        assertEquals(
            fixture.expected.statsAfter.rarestSpotID?.let { GoldenFixtureSupport.normalizeUuid(it) },
            stats.rarestSpot?.id,
        )
        fixture.expected.statsAfter.achievementValues.forEach { (achId, expectedVal) ->
            assertEquals("Achievement $achId", expectedVal, stats.achievements.first { it.id == achId }.currentValue)
        }

        assertEquals("alreadyIdentified", fixture.expected.secondIdentifyError)
        try {
            spottingRepository.identifySpotting(
                IdentifySpottingRequest(
                    spottingId = init.id,
                    targetTrainCatalogId = fixture.input.identifyAction.targetCatalogID,
                ),
            )
            fail("Expected SpottingError.AlreadyIdentified on second identify call")
        } catch (_: SpottingError.AlreadyIdentified) {
            // expected
        }
    }

    // MARK: - G06: Unassign Spotting (Room SQLite + PhotoFileStore)

    @Serializable
    private data class G06Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class Initial(
            val id: String,
            val trainCatalogID: String,
            val spottedAt: String,
            val hasPhoto: Boolean,
            val isCustomCoverForTrain: Boolean,
        )

        @Serializable
        data class Update(
            val trainCatalogID: String? = null,
            val stationOrLocationName: String? = null,
            val tzNumber: String? = null,
            val notes: String? = null,
            val hasPhoto: Boolean,
        )

        @Serializable
        data class Input(val initialSpotting: Initial, val updateAction: Update)

        @Serializable
        data class Expected(
            val isUnidentified: Boolean,
            val isPendingIdentification: Boolean,
            val pointsEarned: Int,
            val previousTrainCustomCoverCleared: Boolean,
            val previousTrainCustomCoverSpottingID: String? = null,
            val totalScore: Int,
            val totalSpottings: Int,
            val unidentifiedSpottingCount: Int,
        )
    }

    @Test
    fun g06UnassignSpottingTransitionsToPendingAndClearsCover() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G06Fixture>(
            "shared/fixtures/gamification/g06_unassign_spotting.json",
        )
        assertEquals("G06", fixture.fixtureId)

        val init = fixture.input.initialSpotting
        val normId = GoldenFixtureSupport.normalizeUuid(init.id)
        val photoFileName = if (init.hasPhoto) {
            val name = photoFileStore.photoFileNameForSpotting(normId)
            photoFileStore.writePhotoAtomic(name, GoldenFixtureSupport.minimalValidJpegBytes())
            name
        } else {
            null
        }
        database.spottingDao().insert(
            SpottingEntity(
                id = normId,
                trainCatalogId = init.trainCatalogID,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(init.spottedAt),
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = null,
                notes = null,
                photoFileName = photoFileName,
                isPendingIdentification = false,
            ),
        )
        if (init.isCustomCoverForTrain) {
            spottingRepository.setCustomCover(init.trainCatalogID, normId)
            assertEquals(normId, database.trainDao().getTrainById(init.trainCatalogID)?.customCoverSpottingId)
        }

        val upd = fixture.input.updateAction
        val updated = spottingRepository.updateSpotting(
            UpdateSpottingRequest(
                spottingId = init.id,
                trainCatalogId = upd.trainCatalogID,
                stationOrLocationName = upd.stationOrLocationName,
                tzNumber = upd.tzNumber,
                notes = upd.notes,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(init.spottedAt),
                photoUpdate = if (upd.hasPhoto) PhotoUpdate.Keep else PhotoUpdate.Remove,
            ),
        )

        assertEquals(fixture.expected.isUnidentified, updated.isUnidentified)
        assertEquals(fixture.expected.isPendingIdentification, updated.isPendingIdentification)

        val prevTrain = database.trainDao().getTrainById(init.trainCatalogID)
        assertNotNull(prevTrain)
        assertEquals(fixture.expected.previousTrainCustomCoverCleared, prevTrain?.customCoverSpottingId == null)
        assertEquals(fixture.expected.previousTrainCustomCoverSpottingID, prevTrain?.customCoverSpottingId)

        val allSpottings = spottingRepository.observeAllSpottings().first()
        val trainStates = spottingRepository.observeTrainStates().first()
        val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = allSpottings,
            rarityByCatalogId = rarityByCatalogId(trainStates),
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.pointsEarned, pointsMap[updated.id])

        val stats = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = allSpottings,
            rules = bundle.gamificationRules,
            trainStates = trainStates,
        )
        assertEquals(fixture.expected.totalScore, stats.totalScore)
        assertEquals(fixture.expected.totalSpottings, stats.totalSpottings)
        assertEquals(fixture.expected.unidentifiedSpottingCount, stats.unidentifiedSpottingCount)
    }

    // MARK: - G07: Legacy v2.0 Orphan (Room SQLite)

    @Serializable
    private data class G07Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class Initial(
            val id: String,
            val trainCatalogID: String? = null,
            val isPendingIdentification: Boolean,
            val spottedAt: String,
            val stationOrLocationName: String? = null,
            val notes: String? = null,
            val hasPhoto: Boolean,
        )

        @Serializable
        data class Edit(
            val trainCatalogID: String? = null,
            val stationOrLocationName: String? = null,
            val tzNumber: String? = null,
            val notes: String? = null,
            val hasPhoto: Boolean,
        )

        @Serializable
        data class Input(val initialSpotting: Initial, val editMetadataAction: Edit)

        @Serializable
        data class Before(
            val isLegacyUnlinked: Boolean,
            val isUnidentified: Boolean,
            val pointsEarned: Int,
            val totalScore: Int,
            val totalSpottings: Int,
            val unidentifiedSpottingCount: Int,
        )

        @Serializable
        data class After(
            val isLegacyUnlinked: Boolean,
            val isUnidentified: Boolean,
            val isPendingIdentification: Boolean,
            val pointsEarned: Int,
            val stationOrLocationName: String? = null,
            val notes: String? = null,
        )

        @Serializable
        data class Expected(val beforeEdit: Before, val afterEdit: After)
    }

    @Test
    fun g07LegacyV20OrphanRetains50XPAfterEdit() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G07Fixture>(
            "shared/fixtures/gamification/g07_legacy_v20_orphan.json",
        )
        assertEquals("G07", fixture.fixtureId)

        val init = fixture.input.initialSpotting
        val normId = GoldenFixtureSupport.normalizeUuid(init.id)
        database.spottingDao().insert(
            SpottingEntity(
                id = normId,
                trainCatalogId = init.trainCatalogID,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(init.spottedAt),
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = init.stationOrLocationName,
                notes = init.notes,
                photoFileName = null,
                isPendingIdentification = init.isPendingIdentification,
            ),
        )

        val beforeSpots = spottingRepository.observeAllSpottings().first()
        val beforeSpot = beforeSpots.single()
        val beforePoints = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = beforeSpots,
            rarityByCatalogId = rarityByCatalogId(),
            rules = bundle.gamificationRules,
        )
        val beforeStats = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = beforeSpots,
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.beforeEdit.isLegacyUnlinked, beforeSpot.isLegacyUnlinked)
        assertEquals(fixture.expected.beforeEdit.isUnidentified, beforeSpot.isUnidentified)
        assertEquals(fixture.expected.beforeEdit.pointsEarned, beforePoints[beforeSpot.id])
        assertEquals(fixture.expected.beforeEdit.totalScore, beforeStats.totalScore)
        assertEquals(fixture.expected.beforeEdit.totalSpottings, beforeStats.totalSpottings)
        assertEquals(fixture.expected.beforeEdit.unidentifiedSpottingCount, beforeStats.unidentifiedSpottingCount)

        val edit = fixture.input.editMetadataAction
        val afterSpot = spottingRepository.updateSpotting(
            UpdateSpottingRequest(
                spottingId = init.id,
                trainCatalogId = edit.trainCatalogID,
                stationOrLocationName = edit.stationOrLocationName,
                tzNumber = edit.tzNumber,
                notes = edit.notes,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(init.spottedAt),
                photoUpdate = if (edit.hasPhoto) PhotoUpdate.Keep else PhotoUpdate.Remove,
            ),
        )
        val afterPoints = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = listOf(afterSpot),
            rarityByCatalogId = rarityByCatalogId(),
            rules = bundle.gamificationRules,
        )
        assertEquals(fixture.expected.afterEdit.isLegacyUnlinked, afterSpot.isLegacyUnlinked)
        assertEquals(fixture.expected.afterEdit.isUnidentified, afterSpot.isUnidentified)
        assertEquals(fixture.expected.afterEdit.isPendingIdentification, afterSpot.isPendingIdentification)
        assertEquals(fixture.expected.afterEdit.pointsEarned, afterPoints[afterSpot.id])
        assertEquals(fixture.expected.afterEdit.stationOrLocationName, afterSpot.stationOrLocationName)
        assertEquals(fixture.expected.afterEdit.notes, afterSpot.notes)
    }

    // MARK: - G08: Legacy BR 423 / 430 Step-by-Step Migration (Room SQLite)

    @Serializable
    private data class G08Fixture(
        val fixtureId: String,
        val setup: Setup,
        val steps: List<Step>,
    ) {
        @Serializable
        data class LegacyTrain(
            val catalogID: String,
            val seriesCode: String,
            val category: String,
            val rarity: String,
            val isLegacyEntry: Boolean,
        )

        @Serializable
        data class SpottingInput(
            val id: String,
            val trainCatalogID: String,
            val rarity: String? = null,
            val spottedAt: String,
            val tzNumber: String? = null,
            val stationOrLocationName: String? = null,
            val expectedPoints: Int? = null,
        )

        @Serializable
        data class Setup(
            val legacyTrain: LegacyTrain,
            val otherSpottedLocalTransit: List<SpottingInput>,
            val legacySpottings: List<SpottingInput>,
        )

        @Serializable
        data class Action(val type: String, val spottingID: String, val targetCatalogID: String)

        @Serializable
        data class AchievementState(val currentValue: Int, val targetValue: Int, val isUnlocked: Boolean)

        @Serializable
        data class Reward(val isFirstCatch: Boolean, val isNewTzUnit: Boolean, val earnedPoints: Int)

        @Serializable
        data class StepExpected(
            val identifyReward: Reward? = null,
            val legacyEntryExists: Boolean,
            val legacySpotCount: Int,
            val br423SpotCount: Int,
            val br430SpotCount: Int,
            val totalTrainsInCatalog: Int,
            val uniqueTrainsSpotted: Int,
            val totalSpottings: Int,
            val spottingScore: Int,
            val legacySpottingPoints: Map<String, Int>? = null,
            val regioCommuter: AchievementState,
            val grossstadtkind: AchievementState,
            val userRank: String,
        )

        @Serializable
        data class Step(val step: String, val action: Action? = null, val expected: StepExpected)
    }

    @Test
    fun g08Legacy423430StepByStepMigration() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G08Fixture>(
            "shared/fixtures/catalog/g08_legacy_423_430_migration.json",
        )
        assertEquals("G08", fixture.fixtureId)

        val legacySpec = fixture.setup.legacyTrain
        database.withTransaction {
            seeder.ensureLegacyPlaceholderInCurrentTransaction(bundle.trainCatalog.legacyPlaceholder)
            for (s in fixture.setup.otherSpottedLocalTransit) {
                if (s.rarity != null) {
                    val catalogTrain = catalogSnapshot.trains.first { it.catalogId == s.trainCatalogID }
                    assertEquals(RarityTier.fromJsonValue(s.rarity), catalogTrain.rarity)
                }
                database.spottingDao().insert(
                    SpottingEntity(
                        id = GoldenFixtureSupport.normalizeUuid(s.id),
                        trainCatalogId = s.trainCatalogID,
                        spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(s.spottedAt),
                        tzNumber = s.tzNumber,
                        latitude = null,
                        longitude = null,
                        stationOrLocationName = s.stationOrLocationName,
                        notes = null,
                        photoFileName = null,
                        isPendingIdentification = false,
                    ),
                )
            }
            for (s in fixture.setup.legacySpottings) {
                database.spottingDao().insert(
                    SpottingEntity(
                        id = GoldenFixtureSupport.normalizeUuid(s.id),
                        trainCatalogId = s.trainCatalogID,
                        spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(s.spottedAt),
                        tzNumber = s.tzNumber,
                        latitude = null,
                        longitude = null,
                        stationOrLocationName = s.stationOrLocationName,
                        notes = null,
                        photoFileName = null,
                        isPendingIdentification = false,
                    ),
                )
            }
        }

        val initialPoints = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = spottingRepository.observeAllSpottings().first(),
            rarityByCatalogId = rarityByCatalogId(spottingRepository.observeTrainStates().first()),
            rules = bundle.gamificationRules,
        )
        fixture.setup.otherSpottedLocalTransit.forEach { s ->
            if (s.expectedPoints != null) {
                assertEquals(
                    "Expected points for ${s.trainCatalogID}",
                    s.expectedPoints,
                    initialPoints[GoldenFixtureSupport.normalizeUuid(s.id)],
                )
            }
        }

        for (step in fixture.steps) {
            if (step.action != null) {
                assertEquals("identify", step.action.type)
                val reward = spottingRepository.identifySpotting(
                    IdentifySpottingRequest(
                        spottingId = step.action.spottingID,
                        targetTrainCatalogId = step.action.targetCatalogID,
                    ),
                )
                step.expected.identifyReward?.let { expReward ->
                    assertEquals("Step ${step.step}", expReward.isFirstCatch, reward.isFirstCatch)
                    assertEquals("Step ${step.step}", expReward.isNewTzUnit, reward.isNewTzUnit)
                    assertEquals("Step ${step.step}", expReward.earnedPoints, reward.earnedPoints)
                }
            }

            val trainStates = spottingRepository.observeTrainStates().first()
            val spottings = spottingRepository.observeAllSpottings().first()
            val legacyInStore = trainStates.firstOrNull { it.catalogId == legacySpec.catalogID }
            assertEquals("Step ${step.step}: legacyEntryExists", step.expected.legacyEntryExists, legacyInStore != null)
            assertEquals(
                "Step ${step.step}: legacySpotCount",
                step.expected.legacySpotCount,
                spottings.count { it.trainCatalogId == legacySpec.catalogID },
            )
            assertEquals(
                "Step ${step.step}: br423SpotCount",
                step.expected.br423SpotCount,
                spottings.count { it.trainCatalogId == "s_bahn_br423" },
            )
            assertEquals(
                "Step ${step.step}: br430SpotCount",
                step.expected.br430SpotCount,
                spottings.count { it.trainCatalogId == "s_bahn_br430" },
            )

            val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
                spottings = spottings,
                rarityByCatalogId = rarityByCatalogId(trainStates),
                rules = bundle.gamificationRules,
            )
            step.expected.legacySpottingPoints?.forEach { (id, expectedPts) ->
                assertEquals(
                    "Step ${step.step}: legacy spot $id",
                    expectedPts,
                    pointsMap[GoldenFixtureSupport.normalizeUuid(id)],
                )
            }

            val stats = StatsCalculator.computeStats(
                activeTrains = catalogSnapshot.trains,
                allSpottings = spottings,
                rules = bundle.gamificationRules,
                trainStates = trainStates,
            )
            assertEquals("Step ${step.step}", step.expected.totalTrainsInCatalog, stats.totalTrainsInCatalog)
            assertEquals("Step ${step.step}", step.expected.uniqueTrainsSpotted, stats.uniqueTrainsSpotted)
            assertEquals("Step ${step.step}", step.expected.totalSpottings, stats.totalSpottings)
            assertEquals("Step ${step.step}", step.expected.spottingScore, stats.spottingScore)
            assertEquals("Step ${step.step}", step.expected.userRank, stats.userRank.id)

            val regio = stats.achievements.first { it.id == "regio_commuter" }
            assertEquals("Step ${step.step}: regio_commuter.currentValue", step.expected.regioCommuter.currentValue, regio.currentValue)
            assertEquals("Step ${step.step}: regio_commuter.targetValue", step.expected.regioCommuter.targetValue, regio.targetValue)
            assertEquals("Step ${step.step}: regio_commuter.isUnlocked", step.expected.regioCommuter.isUnlocked, regio.isUnlocked)

            val stadt = stats.achievements.first { it.id == "grossstadtkind" }
            assertEquals("Step ${step.step}: grossstadtkind.currentValue", step.expected.grossstadtkind.currentValue, stadt.currentValue)
            assertEquals("Step ${step.step}: grossstadtkind.targetValue", step.expected.grossstadtkind.targetValue, stadt.targetValue)
            assertEquals("Step ${step.step}: grossstadtkind.isUnlocked", step.expected.grossstadtkind.isUnlocked, stadt.isUnlocked)
        }
    }

    // MARK: - G09: BR 605 DMU Classification

    @Serializable
    private data class G09Fixture(
        val fixtureId: String,
        val input: Input,
        val expected: Expected,
    ) {
        @Serializable
        data class SpottingInput(
            val id: String,
            val trainCatalogID: String,
            val spottedAt: String,
            val expectedIsDMU: Boolean,
        )

        @Serializable
        data class Input(
            val spottingsStep1: List<SpottingInput>,
            val additionalSpottingStep2: SpottingInput,
        )

        @Serializable
        data class Step1(
            val aufDemLandCurrentValue: Int,
            val aufDemLandUnlocked: Boolean,
            val specialLuckUnlocked: Boolean,
        )

        @Serializable
        data class Step2(val aufDemLandCurrentValue: Int, val aufDemLandUnlocked: Boolean)

        @Serializable
        data class Expected(
            val afterStep1: Step1,
            val afterStep2: Step2,
            val allCatalogDMUTrainIDs: List<String>,
        )
    }

    @Test
    fun g09BR605NotCountedAsDMU() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G09Fixture>(
            "shared/fixtures/gamification/g09_br605_dmu_classification.json",
        )
        assertEquals("G09", fixture.fixtureId)

        val actualDmus = catalogSnapshot.trains.filter { it.isDieselMultipleUnit }.map { it.catalogId }.toSet()
        assertEquals(fixture.expected.allCatalogDMUTrainIDs.toSet(), actualDmus)

        val byId = catalogSnapshot.trains.associateBy { it.catalogId }
        val step1Spots = fixture.input.spottingsStep1.map { s ->
            val train = requireNotNull(byId[s.trainCatalogID])
            assertEquals("DMU flag for ${s.trainCatalogID}", s.expectedIsDMU, train.isDieselMultipleUnit)
            SpottingRecord(
                id = GoldenFixtureSupport.normalizeUuid(s.id),
                trainCatalogId = train.catalogId,
                spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(s.spottedAt),
                isPendingIdentification = false,
            )
        }

        val stats1 = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = step1Spots,
            rules = bundle.gamificationRules,
        )
        val dmu1 = stats1.achievements.first { it.id == "auf_dem_land" }
        val special1 = stats1.achievements.first { it.id == "special_luck" }
        assertEquals(fixture.expected.afterStep1.aufDemLandCurrentValue, dmu1.currentValue)
        assertEquals(fixture.expected.afterStep1.aufDemLandUnlocked, dmu1.isUnlocked)
        assertEquals(fixture.expected.afterStep1.specialLuckUnlocked, special1.isUnlocked)

        val s2 = fixture.input.additionalSpottingStep2
        val train2 = requireNotNull(byId[s2.trainCatalogID])
        assertEquals(s2.expectedIsDMU, train2.isDieselMultipleUnit)
        val spot2 = SpottingRecord(
            id = GoldenFixtureSupport.normalizeUuid(s2.id),
            trainCatalogId = train2.catalogId,
            spottedAtEpochMs = GoldenFixtureSupport.parseIso8601EpochMs(s2.spottedAt),
            isPendingIdentification = false,
        )
        val stats2 = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = step1Spots + spot2,
            rules = bundle.gamificationRules,
        )
        val dmu2 = stats2.achievements.first { it.id == "auf_dem_land" }
        assertEquals(fixture.expected.afterStep2.aufDemLandCurrentValue, dmu2.currentValue)
        assertEquals(fixture.expected.afterStep2.aufDemLandUnlocked, dmu2.isUnlocked)
    }

    // MARK: - G10: Achievements, Ranks & Level Boundaries

    @Serializable
    private data class G10Fixture(
        val fixtureId: String,
        val levelFormula: LevelFormula,
        val rankBoundaries: List<RankBoundary>,
        val ranks: List<RankDef>,
        val achievements: List<AchievementDef>,
    ) {
        @Serializable
        data class LevelCase(val totalScore: Int, val expectedLevel: Int)

        @Serializable
        data class LevelFormula(
            val levelStepXP: Int,
            val minLevel: Int,
            val testCases: List<LevelCase>,
        )

        @Serializable
        data class RankBoundary(
            val totalScore: Int,
            val expectedRankID: String,
            val expectedRankTitle: String,
            val expectedPointsToNextRank: Int? = null,
        )

        @Serializable
        data class RankDef(
            val id: String,
            val title: String,
            val minScore: Int,
            val iconSfSymbol: String,
        )

        @Serializable
        data class AchievementDef(
            val id: String,
            val title: String,
            val description: String,
            val targetValue: Int,
            val dynamicTarget: String? = null,
        )
    }

    @Test
    fun g10AchievementsRanksAndLevelBoundaries() = runTest {
        val fixture = GoldenFixtureSupport.loadJson<G10Fixture>(
            "shared/fixtures/gamification/g10_achievements_and_ranks.json",
        )
        assertEquals("G10", fixture.fixtureId)

        val rules = bundle.gamificationRules
        assertEquals(fixture.levelFormula.levelStepXP, rules.progression.levelStepXP)
        assertEquals(fixture.levelFormula.minLevel, rules.progression.minLevel)

        // Ränge exakt prüfen
        assertEquals(fixture.ranks.size, rules.progression.ranks.size)
        rules.progression.ranks.zip(fixture.ranks).forEach { (actual, expected) ->
            assertEquals(expected.id, actual.id)
            assertEquals(expected.title, actual.title)
            assertEquals(expected.minScore, actual.minScore)
        }

        // Level- & Rang-Grenzen über echte `StatsCalculator.computeStats(...)` Logik prüfen
        fun statsForScore(score: Int) = StatsCalculator.computeStats(
            activeTrains = catalogSnapshot.trains,
            allSpottings = emptyList(),
            rules = rules,
            bingoStats = BingoStatsInput(totalBingoXP = score),
        )

        fixture.levelFormula.testCases.forEach { tc ->
            assertEquals("Level for score ${tc.totalScore}", tc.expectedLevel, statsForScore(tc.totalScore).level)
        }
        fixture.rankBoundaries.forEach { boundary ->
            val stats = statsForScore(boundary.totalScore)
            assertEquals("Rank ID for score ${boundary.totalScore}", boundary.expectedRankID, stats.userRank.id)
            assertEquals("Rank title for score ${boundary.totalScore}", boundary.expectedRankTitle, stats.userRank.title)
            assertEquals(
                "pointsToNextRank for score ${boundary.totalScore}",
                boundary.expectedPointsToNextRank,
                stats.pointsToNextRank,
            )
        }

        // Alle 14 Achievements in exakter Reihenfolge
        val emptyStats = statsForScore(0)
        assertEquals(fixture.achievements.size, emptyStats.achievements.size)
        emptyStats.achievements.zip(fixture.achievements).forEach { (actual, expected) ->
            assertEquals(expected.id, actual.id)
            assertEquals(expected.title, actual.title)
            assertEquals(expected.description, actual.description)
            assertEquals("Target for ${expected.id}", expected.targetValue, actual.targetValue)
            val rule = rules.achievements.first { it.id == expected.id }
            assertEquals("dynamicTarget for ${expected.id}", expected.dynamicTarget, rule.dynamicTarget)
        }
    }

    // MARK: - G11: Tokenized Search (de_DE)

    @Serializable
    private data class G11Fixture(
        val fixtureId: String,
        val locale: String,
        val cases: List<SearchCase>,
    ) {
        @Serializable
        data class SearchCase(
            val id: String,
            val query: String,
            val mustInclude: List<String>,
            val mustExclude: List<String>,
        )
    }

    @Test
    fun g11TokenizedSearchDeDE() {
        val fixture = GoldenFixtureSupport.loadJson<G11Fixture>(
            "shared/fixtures/search/g11_tokenized_search.json",
        )
        assertEquals("G11", fixture.fixtureId)
        assertEquals("de_DE", fixture.locale)
        assertEquals(50, catalogSnapshot.trains.size)

        fixture.cases.forEach { tc ->
            val matchedIds = TrainCatalogSearch
                .filterAndSort(activeTrains = catalogSnapshot.trains, searchQuery = tc.query)
                .map { it.catalogId }
                .toSet()
            tc.mustInclude.forEach { requiredId ->
                assertTrue("Case ${tc.id} ('${tc.query}') must include $requiredId", requiredId in matchedIds)
            }
            tc.mustExclude.forEach { excludedId ->
                assertFalse("Case ${tc.id} ('${tc.query}') must exclude $excludedId", excludedId in matchedIds)
            }
        }
    }
}
