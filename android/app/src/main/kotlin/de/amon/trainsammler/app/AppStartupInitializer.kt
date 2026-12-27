package de.amon.trainsammler.app

import de.amon.trainsammler.data.storage.OrphanCleanupResult
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Zustand der einmaligen asynchronen App-Startinitialisierung (Seeding + Orphan-Cleanup).
 */
sealed interface StartupInitState {
    data object Idle : StartupInitState
    data object Running : StartupInitState
    data class Ready(val orphanCleanup: OrphanCleanupResult) : StartupInitState
    data class Failed(val message: String) : StartupInitState
}

/**
 * Führt die nicht-blockierende Startinitialisierung genau einmal außerhalb des Main-Threads aus:
 * 1. `spottingRepository.ensureSeeded()`
 * 2. `spottingRepository.reconcileOrphanPhotos(minTempAgeMs = 60_000L)`
 *
 * Mutex-gesichert, idempotent sobald [StartupInitState.Ready] erreicht ist, wiederholbar nach
 * [StartupInitState.Failed] und sauber transparent für [CancellationException].
 */
class AppStartupInitializer(
    private val spottingRepository: SpottingRepositoryContract,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val minTempAgeMs: Long = DEFAULT_MIN_TEMP_AGE_MS,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<StartupInitState>(StartupInitState.Idle)
    val state: StateFlow<StartupInitState> = _state.asStateFlow()

    /**
     * Startet die Initialisierung asynchron auf [ioDispatcher] im gegebenen [scope].
     * Gibt `null` zurück, falls [StartupInitState.Ready] bereits erreicht wurde.
     */
    fun startAsync(scope: CoroutineScope): Job? {
        if (_state.value is StartupInitState.Ready) return null
        return scope.launch(ioDispatcher) {
            ensureInitialized()
        }
    }

    /**
     * Führt Seeding und anschließendes Orphan-Photo-Cleanup serialisiert aus.
     * - Bereits `Ready`: gibt den bestehenden Zustand ohne erneute Repository-Aufrufe zurück.
     * - Vorheriges `Failed` oder `Idle`: führt die Initialisierung (erneut) aus.
     * - `CancellationException`: setzt `Running` auf `Idle` zurück und wirft unverändert weiter.
     */
    suspend fun ensureInitialized(): StartupInitState {
        val snapshot = _state.value
        if (snapshot is StartupInitState.Ready) return snapshot

        return withContext(ioDispatcher) {
            mutex.withLock {
                val lockedState = _state.value
                if (lockedState is StartupInitState.Ready) return@withLock lockedState

                _state.value = StartupInitState.Running
                try {
                    spottingRepository.ensureSeeded()
                    val orphanCleanup = spottingRepository.reconcileOrphanPhotos(
                        minTempAgeMs = minTempAgeMs,
                    )
                    StartupInitState.Ready(orphanCleanup).also { _state.value = it }
                } catch (cancelled: CancellationException) {
                    if (_state.value is StartupInitState.Running) {
                        _state.value = StartupInitState.Idle
                    }
                    throw cancelled
                } catch (error: Exception) {
                    val reason = error.message?.takeIf { it.isNotBlank() }
                        ?: error::class.simpleName
                        ?: "Startinitialisierung fehlgeschlagen"
                    StartupInitState.Failed(message = reason).also { _state.value = it }
                }
            }
        }
    }

    companion object {
        const val DEFAULT_MIN_TEMP_AGE_MS: Long = 60_000L
    }
}
