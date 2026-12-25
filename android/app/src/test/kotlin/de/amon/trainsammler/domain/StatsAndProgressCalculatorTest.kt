package de.amon.trainsammler.domain

import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.stats.BingoStatsInput
import de.amon.trainsammler.domain.stats.CollectionProgressCalculator
import de.amon.trainsammler.domain.stats.StatsCalculator
import de.amon.trainsammler.generatedSharedAssetsDir
import java.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsAndProgressCalculatorTest {
    private val loader by lazy { SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir())) }
    private val rules: GamificationRulesDto by lazy { loader.loadGamificationRules() }

    private suspend fun loadSnapshot(testScheduler: kotlinx.coroutines.test.TestCoroutineScheduler): CatalogSnapshot {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return SharedCatalogRepository(loader = loader, ioDispatcher = dispatcher).loadCatalogSnapshot()
    }

    private fun epoch(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun collectionProgress_capsIncompleteAt99Percent() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val empty = CollectionProgressCalculator.calculate(emptyList(), emptySet())
        assertEquals(0, empty.percentageInt)
        assertFalse(empty.isComplete)

        val allIds = snapshot.trains.map { it.catalogId }.toSet()
        val complete = CollectionProgressCalculator.calculate(snapshot.trains, allIds)
        assertEquals(100, complete.percentageInt)
        assertTrue(complete.isComplete)
        assertEquals(0, complete.remainingCount)

        // Build 200 synthetic trains by duplicating catalog entries to force 199/200 = 99.5%
        val twoHundred = (0 until 200).map { idx ->
            snapshot.trains[idx % snapshot.trains.size].copy(catalogId = "t_$idx")
        }
        val almostAll = (0 until 199).map { "t_$it" }.toSet()
        val almostComplete = CollectionProgressCalculator.calculate(twoHundred, almostAll)
        assertEquals(99, almostComplete.percentageInt)
        assertEquals(1, almostComplete.remainingCount)
        assertFalse(almostComplete.isComplete)
    }

    @Test
    fun achievements_matchExactGamificationJsonOrderAndDynamicTarget() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val stats = StatsCalculator.computeStats(
            activeTrains = snapshot.trains,
            allSpottings = emptyList(),
            rules = rules,
        )

        assertEquals(rules.achievements.map { it.id }, stats.achievements.map { it.id })
        assertEquals(14, stats.achievements.size)

        val expectedRegionalCount = snapshot.trains.count { it.category == TrainCategory.REGIONAL }
        val nahverkehr = stats.achievements.single { it.id == "nahverkehrsexperte" }
        assertEquals(expectedRegionalCount, nahverkehr.targetValue)
        assertEquals("beginner", stats.userRank.id)
        assertEquals(1, stats.level)
        assertEquals(500, stats.pointsToNextRank)
        assertEquals(0.0, stats.rankProgress, 0.0001)
    }

    @Test
    fun regioCommuter_countsLegacy423430WithoutDoubleCounting() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val legacyState = PersistedTrainState(
            catalogId = snapshot.legacy423430CatalogId,
            seriesCode = "BR 423 / 430",
            commercialName = "S-Bahn Triebzug (Altbestand)",
            rarity = RarityTier.COMMON,
            category = TrainCategory.S_BAHN,
            isLegacyEntry = true,
        )
        val baseSpots = listOf(
            SpottingRecord("10000000-0000-0000-0000-000000000001", "desiro_hc", epoch("2026-05-01T08:00:00Z")),
            SpottingRecord("10000000-0000-0000-0000-000000000002", "talent_2", epoch("2026-05-01T09:00:00Z")),
            SpottingRecord("10000000-0000-0000-0000-000000000003", "flirt_3", epoch("2026-05-01T10:00:00Z")),
            SpottingRecord("10000000-0000-0000-0000-000000000004", "mireo", epoch("2026-05-01T11:00:00Z")),
            SpottingRecord("10000000-0000-0000-0000-000000000101", snapshot.legacy423430CatalogId, epoch("2026-05-01T12:00:00Z")),
            SpottingRecord("10000000-0000-0000-0000-000000000102", snapshot.legacy423430CatalogId, epoch("2026-05-01T13:00:00Z")),
        )

        val before = StatsCalculator.computeStats(
            activeTrains = snapshot.trains,
            allSpottings = baseSpots,
            rules = rules,
            trainStates = listOf(legacyState),
        )
        assertEquals(5, before.achievements.single { it.id == "regio_commuter" }.currentValue)
        assertTrue(before.achievements.single { it.id == "regio_commuter" }.isUnlocked)
        assertEquals(1700, before.spottingScore)

        // Move first legacy spotting to s_bahn_br423 -> must remain 5 (no double count!)
        val afterFirst = baseSpots.toMutableList().also { list ->
            list[4] = list[4].copy(trainCatalogId = "s_bahn_br423")
        }
        val mid = StatsCalculator.computeStats(
            activeTrains = snapshot.trains,
            allSpottings = afterFirst,
            rules = rules,
            trainStates = listOf(legacyState),
        )
        assertEquals(5, mid.achievements.single { it.id == "regio_commuter" }.currentValue)
        assertEquals(1, mid.achievements.single { it.id == "grossstadtkind" }.currentValue)
        assertEquals(1800, mid.spottingScore)
    }

    @Test
    fun aufDemLand_excludesBr605AndCountsOnlyRealDmus() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val spots = listOf(
            SpottingRecord("20000000-0000-0000-0000-000000000801", "advanced_trainlab", epoch("2026-06-04T08:00:00Z")),
            SpottingRecord("20000000-0000-0000-0000-000000000802", "coradia_lint", epoch("2026-06-04T08:05:00Z")),
            SpottingRecord("20000000-0000-0000-0000-000000000803", "desiro_classic_642", epoch("2026-06-04T08:10:00Z")),
        )
        val step1 = StatsCalculator.computeStats(snapshot.trains, spots, rules)
        assertEquals(2, step1.achievements.single { it.id == "auf_dem_land" }.currentValue)
        assertFalse(step1.achievements.single { it.id == "auf_dem_land" }.isUnlocked)
        assertTrue(step1.achievements.single { it.id == "special_luck" }.isUnlocked)

        val step2 = StatsCalculator.computeStats(
            snapshot.trains,
            spots + SpottingRecord("20000000-0000-0000-0000-000000000804", "regio_shuttle_650", epoch("2026-06-04T08:15:00Z")),
            rules,
        )
        assertEquals(3, step2.achievements.single { it.id == "auf_dem_land" }.currentValue)
        assertTrue(step2.achievements.single { it.id == "auf_dem_land" }.isUnlocked)
    }

    @Test
    fun zukunftDerSchiene_andBingoStatsAndRankBoundaries() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val hydrogenSpot = SpottingRecord(
            id = "20000000-0000-0000-0000-000000000901",
            trainCatalogId = "coradia_ilint",
            spottedAtEpochMs = epoch("2026-06-04T09:00:00Z"),
        )
        val stats = StatsCalculator.computeStats(
            activeTrains = snapshot.trains,
            allSpottings = listOf(hydrogenSpot),
            rules = rules,
            bingoStats = BingoStatsInput(
                completedTrips = 2,
                achievedBingos = 1,
                totalIncidents = 8,
                totalBingoXP = 5000,
            ),
        )
        assertTrue(stats.achievements.single { it.id == "zukunft_der_schiene" }.isUnlocked)
        assertTrue(stats.achievements.single { it.id == "bingo_champ" }.isUnlocked)
        assertEquals(2, stats.completedBingoTrips)
        assertEquals(1, stats.achievedBingos)
        assertEquals(8, stats.totalBingoIncidents)
        assertEquals(stats.spottingScore + 5000, stats.totalScore)
        // coradia_ilint first catch (rare: 2 x 500 = 1000 XP) + 5000 bingo XP = 6000 XP -> legend
        assertEquals("legend", stats.userRank.id)
        assertEquals(stats.totalScore / 1000 + 1, stats.level)
    }

    @Test
    fun rankBoundaries_matchAllFiveRanksAndLegendHasNoNextRank() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val cases = listOf(
            0 to ("beginner" to 500),
            499 to ("beginner" to 1),
            500 to ("scout" to 1000),
            1499 to ("scout" to 1),
            1500 to ("enthusiast" to 1500),
            2999 to ("enthusiast" to 1),
            3000 to ("master" to 3000),
            5999 to ("master" to 1),
            6000 to ("legend" to null),
        )
        for ((score, expected) in cases) {
            val stats = StatsCalculator.computeStats(
                activeTrains = snapshot.trains,
                allSpottings = emptyList(),
                rules = rules,
                bingoStats = BingoStatsInput(totalBingoXP = score),
            )
            assertEquals("Rank for score $score", expected.first, stats.userRank.id)
            assertEquals("PointsToNext for score $score", expected.second, stats.pointsToNextRank)
            if (expected.second == null) {
                assertNull(stats.nextRank)
                assertEquals(1.0, stats.rankProgress, 0.0001)
            }
        }
    }

    @Test
    fun rarestSpot_tiebreaksByRarityThenPhotoThenNewestThenLowercaseUuid() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val rareNoPhoto = SpottingRecord(
            id = "00000000-0000-0000-0000-000000000001",
            trainCatalogId = "ice_3neo",
            spottedAtEpochMs = epoch("2026-06-10T10:00:00Z"),
            photoFileName = null,
        )
        val rareWithPhotoOld = SpottingRecord(
            id = "00000000-0000-0000-0000-000000000002",
            trainCatalogId = "ice_3neo",
            spottedAtEpochMs = epoch("2026-06-09T10:00:00Z"),
            photoFileName = "2.jpg",
        )
        val rareWithPhotoNewUpper = SpottingRecord(
            id = "00000000-0000-0000-0000-00000000000F",
            trainCatalogId = "ice_3neo",
            spottedAtEpochMs = epoch("2026-06-10T10:00:00Z"),
            photoFileName = "f.jpg",
        )
        val rareWithPhotoNewLower = SpottingRecord(
            id = "00000000-0000-0000-0000-00000000000a",
            trainCatalogId = "ice_3neo",
            spottedAtEpochMs = epoch("2026-06-10T10:00:00Z"),
            photoFileName = "a.jpg",
        )
        val commonWithPhoto = SpottingRecord(
            id = "00000000-0000-0000-0000-000000000003",
            trainCatalogId = "ice_4",
            spottedAtEpochMs = epoch("2026-06-12T10:00:00Z"),
            photoFileName = "3.jpg",
        )
        val unidentifiedWithPhoto = SpottingRecord(
            id = "00000000-0000-0000-0000-000000000004",
            trainCatalogId = null,
            spottedAtEpochMs = epoch("2026-06-15T10:00:00Z"),
            photoFileName = "4.jpg",
            stationOrLocationName = "Berlin Hbf",
            isPendingIdentification = true,
        )

        val stats = StatsCalculator.computeStats(
            activeTrains = snapshot.trains,
            allSpottings = listOf(
                rareNoPhoto,
                rareWithPhotoOld,
                rareWithPhotoNewUpper,
                rareWithPhotoNewLower,
                commonWithPhoto,
                unidentifiedWithPhoto,
            ),
            rules = rules,
        )
        assertEquals(rareWithPhotoNewLower.id, stats.rarestSpot?.id)
        assertEquals(1, stats.unidentifiedSpottingCount)
        assertEquals(5, stats.totalSpottings)
        assertEquals(4, stats.achievements.single { it.id == "photo_spotter" }.currentValue)
        assertEquals(0, stats.achievements.single { it.id == "station_hopper" }.currentValue)
    }
}
