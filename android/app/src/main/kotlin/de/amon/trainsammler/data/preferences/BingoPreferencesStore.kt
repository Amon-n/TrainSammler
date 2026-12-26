package de.amon.trainsammler.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import de.amon.trainsammler.domain.bingo.BingoDifficultyMode
import de.amon.trainsammler.domain.bingo.BingoPreferencesContract
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Lokale DB-Bingo-Einstellungen via Jetpack DataStore Preferences.
 * Diese Werte sind bewusst lokal und NICHT Teil des plattformübergreifenden Backups v2.
 */
class DataStoreBingoPreferencesStore(
    private val dataStore: DataStore<Preferences>,
) : BingoPreferencesContract {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    override fun observeSelectedGridSize(): Flow<Int> =
        dataStore.data.map { prefs ->
            prefs[KEY_SELECTED_GRID_SIZE]?.takeIf { it in VALID_GRID_SIZES } ?: DEFAULT_GRID_SIZE
        }

    override suspend fun getSelectedGridSize(): Int = observeSelectedGridSize().first()

    override suspend fun setSelectedGridSize(size: Int) {
        require(size in VALID_GRID_SIZES) {
            "Ungültige Bingo-Rastergröße: $size (erlaubt: $VALID_GRID_SIZES)"
        }
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_GRID_SIZE] = size
        }
    }

    override fun observeDifficultyMode(): Flow<BingoDifficultyMode> =
        dataStore.data.map { prefs ->
            BingoDifficultyMode.fromStorageKey(prefs[KEY_DIFFICULTY_MODE])
        }

    override suspend fun getDifficultyMode(): BingoDifficultyMode = observeDifficultyMode().first()

    override suspend fun setDifficultyMode(mode: BingoDifficultyMode) {
        dataStore.edit { prefs ->
            prefs[KEY_DIFFICULTY_MODE] = mode.storageKey
        }
    }

    override fun observeRecentBoards(): Flow<List<List<String>>> =
        dataStore.data.map { prefs ->
            decodeRecentBoards(prefs[KEY_RECENT_BOARDS_JSON])
        }

    override suspend fun getRecentBoards(): List<List<String>> = observeRecentBoards().first()

    override suspend fun setRecentBoards(boards: List<List<String>>) {
        val sanitized = boards.map { board -> board.filter { it.isNotBlank() } }
        val encoded = json.encodeToString(sanitized)
        dataStore.edit { prefs ->
            prefs[KEY_RECENT_BOARDS_JSON] = encoded
        }
    }

    private fun decodeRecentBoards(raw: String?): List<List<String>> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<List<String>>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val DEFAULT_STORE_NAME = "bingo_preferences"
        const val DEFAULT_GRID_SIZE = 3
        val VALID_GRID_SIZES = setOf(3, 4, 5)

        val KEY_SELECTED_GRID_SIZE = intPreferencesKey("bingo_selected_grid_size")
        val KEY_DIFFICULTY_MODE = stringPreferencesKey("bingo_difficulty_mode")
        val KEY_RECENT_BOARDS_JSON = stringPreferencesKey("bingo_recent_boards_json")

        private val dataStoresByCanonicalPath = ConcurrentHashMap<String, DataStore<Preferences>>()

        fun create(
            context: Context,
            name: String = DEFAULT_STORE_NAME,
        ): DataStoreBingoPreferencesStore {
            val appContext = context.applicationContext
            return createForFile(appContext.preferencesDataStoreFile(name))
        }

        fun createForFile(file: File): DataStoreBingoPreferencesStore {
            val canonicalPath = file.canonicalPath
            val dataStore = dataStoresByCanonicalPath.computeIfAbsent(canonicalPath) {
                PreferenceDataStoreFactory.create(
                    produceFile = { File(canonicalPath) },
                )
            }
            return DataStoreBingoPreferencesStore(dataStore)
        }
    }
}

/**
 * In-Memory-Implementierung von [BingoPreferencesContract] für schnelle Unit-Tests.
 */
class InMemoryBingoPreferencesStore(
    initialGridSize: Int = DataStoreBingoPreferencesStore.DEFAULT_GRID_SIZE,
    initialDifficultyMode: BingoDifficultyMode = BingoDifficultyMode.REALISTIC,
    initialRecentBoards: List<List<String>> = emptyList(),
) : BingoPreferencesContract {
    private val selectedGridSizeFlow = MutableStateFlow(initialGridSize)
    private val difficultyModeFlow = MutableStateFlow(initialDifficultyMode)
    private val recentBoardsFlow = MutableStateFlow(initialRecentBoards)

    override fun observeSelectedGridSize(): Flow<Int> = selectedGridSizeFlow.asStateFlow()

    override suspend fun getSelectedGridSize(): Int = selectedGridSizeFlow.value

    override suspend fun setSelectedGridSize(size: Int) {
        require(size in DataStoreBingoPreferencesStore.VALID_GRID_SIZES) {
            "Ungültige Bingo-Rastergröße: $size (erlaubt: ${DataStoreBingoPreferencesStore.VALID_GRID_SIZES})"
        }
        selectedGridSizeFlow.value = size
    }

    override fun observeDifficultyMode(): Flow<BingoDifficultyMode> = difficultyModeFlow.asStateFlow()

    override suspend fun getDifficultyMode(): BingoDifficultyMode = difficultyModeFlow.value

    override suspend fun setDifficultyMode(mode: BingoDifficultyMode) {
        difficultyModeFlow.value = mode
    }

    override fun observeRecentBoards(): Flow<List<List<String>>> = recentBoardsFlow.asStateFlow()

    override suspend fun getRecentBoards(): List<List<String>> = recentBoardsFlow.value

    override suspend fun setRecentBoards(boards: List<List<String>>) {
        recentBoardsFlow.value = boards.map { board -> board.filter { it.isNotBlank() } }
    }
}
