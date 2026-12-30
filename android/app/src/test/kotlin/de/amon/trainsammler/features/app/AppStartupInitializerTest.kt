package de.amon.trainsammler.features.app

import de.amon.trainsammler.app.AppStartupInitializer
import de.amon.trainsammler.app.StartupInitState
import de.amon.trainsammler.data.storage.OrphanCleanupResult
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentificationResult
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SavedSpottingResult
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppStartupInitializerTest {
    private class FakeStartupSpottingRepository(
        private val onSeed: suspend () -> Unit = {},
        private val onReconcile: suspend (Long) -> OrphanCleanupResult = {
            OrphanCleanupResult(deletedOrphanPhotos = emptyList(), deletedTempFiles = emptyList())
        },
    ) : SpottingRepositoryContract {
        val events = mutableListOf<String>()
        val seedThreads = mutableListOf<String>()
        val reconcileArgs = mutableListOf<Long>()

        override fun observeAllSpottings(): Flow<List<SpottingRecord>> = emptyFlow()
        override fun observeTrainStates(): Flow<List<PersistedTrainState>> = emptyFlow()

        override suspend fun ensureSeeded() {
            events.add("seed")
            seedThreads.add(Thread.currentThread().name)
            onSeed()
        }

        override suspend fun reconcileOrphanPhotos(minTempAgeMs: Long): OrphanCleanupResult {
            events.add("reconcile:$minTempAgeMs")
            reconcileArgs.add(minTempAgeMs)
            return onReconcile(minTempAgeMs)
        }

        override suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult =
            error("Not used in AppStartupInitializerTest")

        override suspend fun saveUnidentifiedSpotting(request: CreateUnidentifiedSpottingRequest): SpottingRecord =
            error("Not used in AppStartupInitializerTest")

        override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult =
            error("Not used in AppStartupInitializerTest")

        override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord =
            error("Not used in AppStartupInitializerTest")

        override suspend fun deleteSpotting(spottingId: String) =
            error("Not used in AppStartupInitializerTest")

        override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) =
            error("Not used in AppStartupInitializerTest")

        override suspend fun clearCustomCover(trainCatalogId: String) =
            error("Not used in AppStartupInitializerTest")
    }

    @Test
    fun ensureInitialized_runsSeedBeforeReconcileWith60sMinTempAgeAndIsIdempotent() = runTest {
        val expectedCleanup = OrphanCleanupResult(
            deletedOrphanPhotos = listOf("orphan.jpg"),
            deletedTempFiles = listOf("stale.jpg.tmp.1"),
        )
        val repo = FakeStartupSpottingRepository(
            onReconcile = { expectedCleanup },
        )
        val initializer = AppStartupInitializer(
            spottingRepository = repo,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        assertEquals(StartupInitState.Idle, initializer.state.value)

        val first = initializer.ensureInitialized()
        assertEquals(StartupInitState.Ready(expectedCleanup), first)
        assertEquals(StartupInitState.Ready(expectedCleanup), initializer.state.value)
        assertEquals(listOf("seed", "reconcile:60000"), repo.events)
        assertEquals(listOf(60_000L), repo.reconcileArgs)

        // Zweiter Aufruf und startAsync müssen idempotent sein
        val second = initializer.ensureInitialized()
        assertEquals(first, second)
        assertNull(initializer.startAsync(this))
        assertEquals(listOf("seed", "reconcile:60000"), repo.events)
    }

    @Test
    fun ensureInitialized_recoversFromFailureAndAllowsRetry() = runTest {
        var shouldFail = true
        val repo = FakeStartupSpottingRepository(
            onSeed = {
                if (shouldFail) {
                    throw IOException("SQLite temporär gesperrt")
                }
            },
        )
        val initializer = AppStartupInitializer(
            spottingRepository = repo,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        val failed = initializer.ensureInitialized()
        assertTrue(failed is StartupInitState.Failed)
        assertEquals("SQLite temporär gesperrt", (failed as StartupInitState.Failed).message)
        assertEquals(listOf("seed"), repo.events)

        shouldFail = false
        val recovered = initializer.ensureInitialized()
        assertTrue(recovered is StartupInitState.Ready)
        assertEquals(listOf("seed", "seed", "reconcile:60000"), repo.events)
    }

    @Test
    fun ensureInitialized_executesOffCallingThread() = runTest {
        val callerThreadName = Thread.currentThread().name
        val workerExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "trainsammler-test-io-worker")
        }
        val workerDispatcher = workerExecutor.asCoroutineDispatcher()
        try {
            val repo = FakeStartupSpottingRepository()
            val initializer = AppStartupInitializer(
                spottingRepository = repo,
                ioDispatcher = workerDispatcher,
            )

            val result = initializer.ensureInitialized()
            assertTrue(result is StartupInitState.Ready)
            assertEquals(1, repo.seedThreads.size)
            assertNotEquals(callerThreadName, repo.seedThreads.single())
            assertEquals("trainsammler-test-io-worker", repo.seedThreads.single())
        } finally {
            workerDispatcher.close()
            workerExecutor.shutdownNow()
        }
    }

    @Test
    fun ensureInitialized_propagatesCancellationAndResetsStateToIdle() = runTest {
        val enteredSeed = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val repo = FakeStartupSpottingRepository(
            onSeed = {
                enteredSeed.complete(Unit)
                gate.await()
            },
        )
        val initializer = AppStartupInitializer(
            spottingRepository = repo,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        var caughtCancellation: CancellationException? = null
        val job = launch {
            try {
                initializer.ensureInitialized()
                fail("CancellationException erwartet")
            } catch (e: CancellationException) {
                caughtCancellation = e
                throw e
            }
        }

        enteredSeed.await()
        assertEquals(StartupInitState.Running, initializer.state.value)

        job.cancel()
        advanceUntilIdle()

        assertTrue(caughtCancellation != null)
        assertEquals(StartupInitState.Idle, initializer.state.value)
    }
}
