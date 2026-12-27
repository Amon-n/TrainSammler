package de.amon.trainsammler.features.catalog

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import de.amon.trainsammler.data.preferences.DataStoreBingoPreferencesStore
import de.amon.trainsammler.data.preferences.DataStoreTrainDexPreferencesStore
import de.amon.trainsammler.data.preferences.InMemoryTrainDexPreferencesStore
import de.amon.trainsammler.data.preferences.TrainDexViewMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrainDexPreferencesStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun dataStorePreferences_defaultsToGridPersistsAndFallsBackOnMalformedValue() = runTest {
        val file = tempFolder.newFile("train_dex_prefs.preferences_pb")
        val scope = TestScope(StandardTestDispatcher(testScheduler) + Job())
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        val store = DataStoreTrainDexPreferencesStore(dataStore)

        try {
            assertEquals(TrainDexViewMode.GRID, store.getViewMode())

            store.observeViewMode().test {
                assertEquals(TrainDexViewMode.GRID, awaitItem())
                store.setViewMode(TrainDexViewMode.TICKET_LIST)
                assertEquals(TrainDexViewMode.TICKET_LIST, awaitItem())
                store.setViewMode(TrainDexViewMode.GRID)
                assertEquals(TrainDexViewMode.GRID, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            // Persistenz über zweiten Store-Wrapper auf derselben DataStore-Instanz
            store.setViewMode(TrainDexViewMode.TICKET_LIST)
            val reopenedWrapper = DataStoreTrainDexPreferencesStore(dataStore)
            assertEquals(TrainDexViewMode.TICKET_LIST, reopenedWrapper.getViewMode())

            // Ungültiger / veralteter Wert fällt sicher auf GRID zurück
            dataStore.edit { prefs ->
                prefs[DataStoreTrainDexPreferencesStore.KEY_VIEW_MODE] = "legacy_broken_mode"
            }
            assertEquals(TrainDexViewMode.GRID, store.getViewMode())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun fromStorageKey_handlesNullWhitespaceCaseAndUnknownValues() {
        assertEquals(TrainDexViewMode.GRID, TrainDexViewMode.fromStorageKey(null))
        assertEquals(TrainDexViewMode.GRID, TrainDexViewMode.fromStorageKey(""))
        assertEquals(TrainDexViewMode.GRID, TrainDexViewMode.fromStorageKey("unknown"))
        assertEquals(TrainDexViewMode.GRID, TrainDexViewMode.fromStorageKey(" GRID "))
        assertEquals(TrainDexViewMode.TICKET_LIST, TrainDexViewMode.fromStorageKey("TICKET_LIST"))
        assertEquals(TrainDexViewMode.TICKET_LIST, TrainDexViewMode.fromStorageKey(" ticket_list "))
    }

    @Test
    fun create_reusesSingletonDataStoreAndUsesSeparateFileFromBingo() = runTest {
        assertNotEquals(
            DataStoreTrainDexPreferencesStore.DEFAULT_STORE_NAME,
            DataStoreBingoPreferencesStore.DEFAULT_STORE_NAME,
        )
        assertEquals("train_dex_preferences", DataStoreTrainDexPreferencesStore.DEFAULT_STORE_NAME)
        assertEquals("bingo_preferences", DataStoreBingoPreferencesStore.DEFAULT_STORE_NAME)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val storeA = DataStoreTrainDexPreferencesStore.create(context, name = "singleton_train_dex_prefs")
        val storeB = DataStoreTrainDexPreferencesStore.create(context, name = "singleton_train_dex_prefs")
        val bingoStore = DataStoreBingoPreferencesStore.create(context, name = "singleton_bingo_separate_prefs")

        assertEquals(TrainDexViewMode.GRID, storeA.getViewMode())
        storeA.setViewMode(TrainDexViewMode.TICKET_LIST)
        assertEquals(TrainDexViewMode.TICKET_LIST, storeB.getViewMode())

        // Unabhängigkeit vom Bingo-DataStore sicherstellen
        bingoStore.setSelectedGridSize(4)
        assertEquals(TrainDexViewMode.TICKET_LIST, storeA.getViewMode())
        assertEquals(4, bingoStore.getSelectedGridSize())
    }

    @Test
    fun inMemoryPreferences_supportsDefaultAndReactiveUpdates() = runTest {
        val store = InMemoryTrainDexPreferencesStore()
        assertEquals(TrainDexViewMode.GRID, store.getViewMode())

        store.observeViewMode().test {
            assertEquals(TrainDexViewMode.GRID, awaitItem())
            store.setViewMode(TrainDexViewMode.TICKET_LIST)
            assertEquals(TrainDexViewMode.TICKET_LIST, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
