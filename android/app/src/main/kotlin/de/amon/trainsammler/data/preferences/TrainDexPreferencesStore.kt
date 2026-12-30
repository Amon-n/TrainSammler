package de.amon.trainsammler.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Persistierte Darstellungsart des Train-Dex-Katalogs (Sammelraster vs. Fahrkartenliste).
 * Lokal auf dem Gerät gespeichert; bewusst NICHT Teil des plattformübergreifenden Backups v2.
 */
enum class TrainDexViewMode(val storageKey: String) {
    GRID("grid"),
    TICKET_LIST("ticket_list"),
    ;

    companion object {
        fun fromStorageKey(raw: String?): TrainDexViewMode {
            val normalized = raw?.trim()?.lowercase()
            return entries.firstOrNull { it.storageKey == normalized } ?: GRID
        }
    }
}

/**
 * Vertrag für lokale Train-Dex-UI-Einstellungen (entkoppelt von Room-Sichtungen und Bingo-Prefs).
 */
interface TrainDexPreferencesContract {
    fun observeViewMode(): Flow<TrainDexViewMode>
    suspend fun getViewMode(): TrainDexViewMode
    suspend fun setViewMode(mode: TrainDexViewMode)
}

/**
 * DataStore-Implementierung in eigener Datei (`train_dex_preferences`), strikt getrennt von
 * `bingo_preferences`. Nutzt eine kanonische Pfad-Singleton-Cache-Map gegen parallele
 * DataStore-Instanzen auf derselben Datei.
 */
class DataStoreTrainDexPreferencesStore(
    private val dataStore: DataStore<Preferences>,
) : TrainDexPreferencesContract {

    override fun observeViewMode(): Flow<TrainDexViewMode> =
        dataStore.data.map { prefs ->
            TrainDexViewMode.fromStorageKey(prefs[KEY_VIEW_MODE])
        }

    override suspend fun getViewMode(): TrainDexViewMode = observeViewMode().first()

    override suspend fun setViewMode(mode: TrainDexViewMode) {
        dataStore.edit { prefs ->
            prefs[KEY_VIEW_MODE] = mode.storageKey
        }
    }

    companion object {
        const val DEFAULT_STORE_NAME = "train_dex_preferences"
        val DEFAULT_VIEW_MODE = TrainDexViewMode.GRID

        val KEY_VIEW_MODE = stringPreferencesKey("train_dex_view_mode")

        private val dataStoresByCanonicalPath = ConcurrentHashMap<String, DataStore<Preferences>>()

        fun create(
            context: Context,
            name: String = DEFAULT_STORE_NAME,
        ): DataStoreTrainDexPreferencesStore {
            val appContext = context.applicationContext
            return createForFile(appContext.preferencesDataStoreFile(name))
        }

        fun createForFile(file: File): DataStoreTrainDexPreferencesStore {
            val canonicalPath = file.canonicalPath
            val dataStore = dataStoresByCanonicalPath.computeIfAbsent(canonicalPath) {
                PreferenceDataStoreFactory.create(
                    produceFile = { File(canonicalPath) },
                )
            }
            return DataStoreTrainDexPreferencesStore(dataStore)
        }
    }
}

/**
 * In-Memory-Implementierung von [TrainDexPreferencesContract] für schnelle Unit-Tests.
 */
class InMemoryTrainDexPreferencesStore(
    initialViewMode: TrainDexViewMode = DataStoreTrainDexPreferencesStore.DEFAULT_VIEW_MODE,
) : TrainDexPreferencesContract {
    private val viewModeFlow = MutableStateFlow(initialViewMode)

    override fun observeViewMode(): Flow<TrainDexViewMode> = viewModeFlow.asStateFlow()

    override suspend fun getViewMode(): TrainDexViewMode = viewModeFlow.value

    override suspend fun setViewMode(mode: TrainDexViewMode) {
        viewModeFlow.value = mode
    }
}
