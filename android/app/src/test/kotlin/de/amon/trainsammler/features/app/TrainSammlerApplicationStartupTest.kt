package de.amon.trainsammler.features.app

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.app.MainActivity
import de.amon.trainsammler.app.StartupInitState
import de.amon.trainsammler.app.TrainSammlerApplication
import de.amon.trainsammler.data.storage.PhotoReadResult
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.golden.GoldenFixtureSupport
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifiziert den realen Produktions-Startpfad über `AndroidManifest.xml`
 * (`TrainSammlerApplication.onCreate()` -> `AppContainer` -> `startupInitializer.startAsync(...)`
 * -> `MainActivity.onCreate()`), bewusst OHNE `application = Application::class`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class TrainSammlerApplicationStartupTest {
    @After
    fun tearDown() {
        val app = ApplicationProvider.getApplicationContext<Context>() as? TrainSammlerApplication ?: return
        runCatching {
            runBlocking {
                withTimeout(5_000L) {
                    app.appContainer.startupInitializer.state.first { state ->
                        state is StartupInitState.Ready || state is StartupInitState.Failed
                    }
                }
            }
        }
        runCatching { app.appContainer.applicationScope.cancel() }
        if (app.appContainer.database.isOpen) {
            app.appContainer.database.close()
        }
        if (app.appContainer.photoFileStore.photosDir.exists()) {
            app.appContainer.photoFileStore.photosDir.deleteRecursively()
        }
        app.deleteDatabase("trainsammler.db")
    }

    @Test(timeout = 20_000L)
    fun realApplicationOnCreate_seedsCatalogLaunchedByManifestAndSupportsMainActivityAndWrites() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(
            "AndroidManifest muss TrainSammlerApplication registrieren, war: ${context::class.java.name}",
            context is TrainSammlerApplication,
        )
        val app = context as TrainSammlerApplication
        val container = app.appContainer

        // 1. Asynchroner Startup-Init aus TrainSammlerApplication.onCreate() muss Ready erreichen
        //    und alle 50 aktiven Baureihen (ohne Legacy-Waise) in trainsammler.db seeden.
        val readyState = runBlocking {
            withTimeout(10_000L) {
                container.startupInitializer.state.first { it is StartupInitState.Ready }
            }
        }
        assertTrue(readyState is StartupInitState.Ready)

        val seededTrains = runBlocking {
            container.spottingRepository.observeTrainStates().first()
        }
        assertEquals(50, seededTrains.size)
        assertTrue(seededTrains.none { it.isLegacyEntry })

        // 2. Schreibzugriff auf denselben produktiven AppContainer bleibt unter writeMutex konsistent
        val saved = runBlocking {
            container.spottingRepository.saveSpotting(
                CreateSpottingRequest(
                    trainCatalogId = "ice_3neo",
                    spottedAtEpochMs = 1_780_309_000_000L,
                    stationOrLocationName = "Köln Hbf",
                    photoBytes = GoldenFixtureSupport.minimalValidJpegBytes(),
                ),
            )
        }
        assertNotNull(saved.spotting.photoFileName)
        val photoRead = runBlocking {
            container.photoFileStore.readPhoto(saved.spotting.photoFileName!!)
        }
        assertTrue("Gespeichertes Foto muss auf Disk intakt sein, war $photoRead", photoRead is PhotoReadResult.Found)

        // 3. MainActivity startet gegen die echte TrainSammlerApplication ohne Cast-/Init-Fehler
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.onActivity { activity ->
                assertTrue(activity.application === app)
            }
        }
    }
}
