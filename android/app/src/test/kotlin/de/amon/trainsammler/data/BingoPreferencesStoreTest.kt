package de.amon.trainsammler.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import app.cash.turbine.test
import de.amon.trainsammler.data.preferences.DataStoreBingoPreferencesStore
import de.amon.trainsammler.data.preferences.InMemoryBingoPreferencesStore
import de.amon.trainsammler.domain.bingo.BingoDifficultyMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BingoPreferencesStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun dataStorePreferences_defaultsPersistAndRecoverFromMalformedJson() = runTest {
        val file = tempFolder.newFile("bingo_prefs.preferences_pb")
        val scope = TestScope(StandardTestDispatcher(testScheduler) + Job())
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        val store = DataStoreBingoPreferencesStore(dataStore)

        try {
            assertEquals(5, store.getSelectedGridSize())
            assertEquals(BingoDifficultyMode.REALISTIC, store.getDifficultyMode())
            assertEquals(emptyList<List<String>>(), store.getRecentBoards())

            store.observeSelectedGridSize().test {
                assertEquals(5, awaitItem())
                store.setSelectedGridSize(4)
                assertEquals(4, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            store.setDifficultyMode(BingoDifficultyMode.CLASSIC)
            assertEquals(BingoDifficultyMode.CLASSIC, store.getDifficultyMode())

            val boards = listOf(listOf("inc_1", "inc_2"), listOf("inc_3"))
            store.setRecentBoards(boards)
            assertEquals(boards, store.getRecentBoards())

            // Invalid grid size must fail loudly.
            var rejected = false
            try {
                store.setSelectedGridSize(6)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue(rejected)

            // Malformed recent boards JSON gracefully falls back to empty list.
            dataStore.edit { prefs ->
                prefs[DataStoreBingoPreferencesStore.KEY_RECENT_BOARDS_JSON] = "{broken"
            }
            assertEquals(emptyList<List<String>>(), store.getRecentBoards())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun inMemoryPreferences_supportsReactiveUpdatesAndValidation() = runTest {
        val store = InMemoryBingoPreferencesStore()

        store.observeDifficultyMode().test {
            assertEquals(BingoDifficultyMode.REALISTIC, awaitItem())
            store.setDifficultyMode(BingoDifficultyMode.CLASSIC)
            assertEquals(BingoDifficultyMode.CLASSIC, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        store.setSelectedGridSize(3)
        assertEquals(3, store.getSelectedGridSize())

        store.setRecentBoards(listOf(listOf("a", "", "b")))
        assertEquals(listOf(listOf("a", "b")), store.getRecentBoards())

        var rejected = false
        try {
            store.setSelectedGridSize(2)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
