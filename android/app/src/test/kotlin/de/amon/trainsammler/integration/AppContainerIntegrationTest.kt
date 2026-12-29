package de.amon.trainsammler.integration

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.app.AppContainer
import de.amon.trainsammler.data.storage.PhotoReadResult
import de.amon.trainsammler.domain.bingo.BingoActionOutcome
import de.amon.trainsammler.domain.bingo.BingoDifficultyMode
import de.amon.trainsammler.domain.bingo.BingoGameEvaluator
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.stats.BingoStatsInput
import de.amon.trainsammler.domain.stats.CollectionProgressCalculator
import de.amon.trainsammler.domain.stats.StatsCalculator
import de.amon.trainsammler.golden.GoldenFixtureSupport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-End-Integrationstest für [AppContainer] (manuelle DI) über echte Room-SQLite-DB,
 * [PhotoFileStore], DataStore Preferences, `BingoGameEngine`, `StatsCalculator`,
 * `CollectionProgressCalculator` und `TrainCatalogSearch`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppContainerIntegrationTest {
    private var container: AppContainer? = null

    @After
    fun tearDown() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        container?.let {
            if (it.database.isOpen) {
                it.database.close()
            }
            if (it.photoFileStore.photosDir.exists()) {
                it.photoFileStore.photosDir.deleteRecursively()
            }
        }
        ctx.deleteDatabase("trainsammler.db")
        container = null
    }

    @Test
    fun appContainerWiresAllWp5ComponentsEndToEnd() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appContainer = AppContainer(context)
        container = appContainer

        // 1. WP4-APIs bleiben intakt
        assertNotNull(appContainer.designTokens)
        val bundle = appContainer.getValidatedBundle()
        val summary = appContainer.loadSummary()
        val snapshot = appContainer.catalogRepository.loadCatalogSnapshot()
        assertEquals(bundle.trainCatalog.trains.size, summary.activeTrainCount)
        assertEquals(50, snapshot.trains.size)
        assertEquals(240, summary.bingoIncidentCount)
        assertEquals(5, summary.rankCount)
        assertEquals(14, summary.achievementCount)

        // 2. Idempotentes Seeding über SpottingRepository
        appContainer.spottingRepository.ensureSeeded()
        val seededStates = appContainer.spottingRepository.observeTrainStates().first()
        assertEquals(50, seededStates.size)
        assertTrue(seededStates.none { it.isLegacyEntry })

        // 3. Identifizierte Sichtung mit echtem Foto + offene Sichtung (0 XP)
        val jpegBytes = GoldenFixtureSupport.minimalValidJpegBytes()
        val identified = appContainer.spottingRepository.saveSpotting(
            CreateSpottingRequest(
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_780_308_000_000L,
                tzNumber = "tz 8012",
                latitude = 50.9429,
                longitude = 6.9589,
                stationOrLocationName = "Köln Hbf",
                notes = "End-to-End",
                photoBytes = jpegBytes,
            ),
        )
        assertTrue(identified.reward.isFirstCatch)
        assertTrue(identified.reward.isNewTzUnit)
        assertNotNull(identified.spotting.photoFileName)
        assertTrue(
            appContainer.photoFileStore.readPhoto(identified.spotting.photoFileName!!) is PhotoReadResult.Found,
        )

        val pending = appContainer.spottingRepository.saveUnidentifiedSpotting(
            CreateUnidentifiedSpottingRequest(
                spottedAtEpochMs = 1_780_308_060_000L,
                stationOrLocationName = "Bonn Hbf",
                notes = "Später bestimmen",
            ),
        )
        assertTrue(pending.isUnidentified)

        // 4. DB-Bingo über createBingoGameEngine() + Room + DataStore
        val bingoEngine = appContainer.createBingoGameEngine()
        val startOutcome = bingoEngine.startNewGame(
            size = 3,
            title = "ICE Köln → Hamburg",
            mode = BingoDifficultyMode.REALISTIC,
        )
        assertTrue("Expected NewGameStarted, got $startOutcome", startOutcome is BingoActionOutcome.NewGameStarted)
        val activeGame = (startOutcome as BingoActionOutcome.NewGameStarted).game
        assertEquals(9, activeGame.cells.size)

        // Obere Reihe (0, 1, 2) abhaken -> Bingo!
        val topRow = activeGame.sortedCells.take(3)
        var lastToggle: BingoActionOutcome? = null
        for (cell in topRow) {
            lastToggle = bingoEngine.toggleCell(cell.id)
        }
        assertTrue(lastToggle is BingoActionOutcome.CellToggled)
        assertTrue((lastToggle as BingoActionOutcome.CellToggled).bingoJustAchieved)

        val finishOutcome = bingoEngine.finishCurrentTrip()
        assertTrue("Expected TripFinished, got $finishOutcome", finishOutcome is BingoActionOutcome.TripFinished)

        val archivedGames = appContainer.bingoRepository.observeArchivedGames().first()
        assertEquals(1, archivedGames.size)
        assertTrue(archivedGames.single().isBingoAchieved)
        val finished = finishOutcome as BingoActionOutcome.TripFinished
        val recentBoards = appContainer.bingoPreferencesStore.getRecentBoards()
        // startNewGame() legt Brett #1 ab, finishCurrentTrip() startet ein neues Brett (#2).
        assertEquals(2, recentBoards.size)
        assertEquals(activeGame.cells.mapNotNull { it.catalogId }, recentBoards[0])
        assertEquals(finished.newActiveGame.cells.mapNotNull { it.catalogId }, recentBoards[1])
        assertEquals(3, appContainer.bingoPreferencesStore.getSelectedGridSize())

        // 5. Kombinierte StatsCalculator-Auswertung
        val allSpottings = appContainer.spottingRepository.observeAllSpottings().first()
        val trainStates = appContainer.spottingRepository.observeTrainStates().first()
        val bingoStats = BingoStatsInput(
            completedTrips = archivedGames.size,
            achievedBingos = archivedGames.count { it.isBingoAchieved },
            totalIncidents = archivedGames.sumOf { BingoGameEvaluator.checkedIncidentsCount(it) },
            totalBingoXP = archivedGames.sumOf { BingoGameEvaluator.earnedXP(it, bundle.gamificationRules) },
        )
        val stats = StatsCalculator.computeStats(
            activeTrains = snapshot.trains,
            allSpottings = allSpottings,
            rules = bundle.gamificationRules,
            bingoStats = bingoStats,
            trainStates = trainStates,
        )
        assertEquals(1, stats.totalSpottings)
        assertEquals(1, stats.unidentifiedSpottingCount)
        assertEquals(stats.spottingScore + stats.bingoScore, stats.totalScore)
        assertEquals(identified.reward.earnedPoints, stats.spottingScore)
        assertTrue(stats.bingoScore > bundle.gamificationRules.bingo.bingoBonusXP)
        assertTrue(stats.achievements.first { it.id == "bingo_champ" }.isUnlocked)
        assertFalse(stats.achievements.first { it.id == "deutschlandticket_ultra" }.isUnlocked)

        // 6. Suche beeinflusst CollectionProgress nicht
        val spottedIds = allSpottings
            .filter { !it.isUnidentified }
            .mapNotNull { it.trainCatalogId }
            .toSet()
        val progressFull = CollectionProgressCalculator.calculate(
            activeTrains = snapshot.trains,
            spottedCatalogIds = spottedIds,
        )
        val filtered = TrainCatalogSearch.filterAndSort(
            activeTrains = snapshot.trains,
            searchQuery = "Wasserstoff",
        )
        assertTrue(filtered.any { it.catalogId == "coradia_ilint" })
        val progressAfterSearch = CollectionProgressCalculator.calculate(
            activeTrains = snapshot.trains,
            spottedCatalogIds = spottedIds,
        )
        assertEquals(progressFull, progressAfterSearch)

        // 7. Löschen entfernt Sichtung & Fotodatei sauber
        appContainer.spottingRepository.deleteSpotting(identified.spotting.id)
        assertEquals(
            PhotoReadResult.Missing,
            appContainer.photoFileStore.readPhoto(identified.spotting.photoFileName!!),
        )
        assertEquals(1, appContainer.spottingRepository.observeAllSpottings().first().size)
    }
}
