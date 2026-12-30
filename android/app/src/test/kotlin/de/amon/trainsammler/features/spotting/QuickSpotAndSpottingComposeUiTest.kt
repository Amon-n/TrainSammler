package de.amon.trainsammler.features.spotting

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.app.AppContainer
import de.amon.trainsammler.app.TrainSammlerApp
import de.amon.trainsammler.data.preferences.TrainDexViewMode
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = Application::class)
class QuickSpotAndSpottingComposeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var appContainer: AppContainer? = null

    @After
    fun tearDown() {
        val container = appContainer ?: return
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (container.database.isOpen) {
            container.database.close()
        }
        if (container.photoFileStore.photosDir.exists()) {
            container.photoFileStore.photosDir.deleteRecursively()
        }
        context.deleteDatabase("trainsammler.db")
        appContainer = null
    }

    @Test
    fun quickSpotBottomSheet_showsActionsInRequiredOrderWithHint() {
        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                QuickSpotBottomSheetContent(
                    onTakePhoto = {},
                    onSelectTrain = {},
                    onPickFromGallery = {},
                    onIdentifyLater = {},
                    onDismiss = {},
                )
            }
        }

        val y1 = composeRule.onNodeWithText("Foto aufnehmen").assertIsDisplayed().getUnclippedBoundsInRoot().top
        val y2 = composeRule.onNodeWithText("Zug auswählen").assertIsDisplayed().getUnclippedBoundsInRoot().top
        val y3 = composeRule.onNodeWithText("Aus Galerie wählen").assertIsDisplayed().getUnclippedBoundsInRoot().top
        val y4 = composeRule.onNodeWithText("Später bestimmen").assertIsDisplayed().getUnclippedBoundsInRoot().top
        val yHint = composeRule.onNodeWithText("Für die Kamera das Plus gedrückt halten.")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
            .top

        assertTrue("Foto aufnehmen muss vor Zug auswählen stehen", y1 < y2)
        assertTrue("Zug auswählen muss vor Aus Galerie wählen stehen", y2 < y3)
        assertTrue("Aus Galerie wählen muss vor Später bestimmen stehen", y3 < y4)
        assertTrue("Hinweis muss unter den Optionen stehen", y4 < yHint)
    }

    @Test
    fun plusLongPress_opensSpottingScreenDirectlyWithoutQuickSpotSheet() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("trainsammler.db")
        val container = AppContainer(context)
        appContainer = container
        runBlocking {
            container.spottingRepository.ensureSeeded()
            container.trainDexPreferencesStore.setViewMode(TrainDexViewMode.GRID)
        }

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false, designTokens = container.designTokens) {
                TrainSammlerApp(appContainer = container)
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("50 Züge").fetchSemanticsNodes().isNotEmpty()
        }

        // Langes Drücken auf den zentralen +-Button -> direkt in Sichtung erfassen (ohne QuickSpotBottomSheet)
        composeRule.onNodeWithContentDescription("Sichtung erfassen")
            .performTouchInput { longClick(center) }

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Sichtung erfassen").fetchSemanticsNodes().isNotEmpty()
        }

        // QuickSpotBottomSheet darf nicht sichtbar sein
        assertTrue(
            "Langdruck darf kein Bottom Sheet öffnen",
            composeRule.onAllNodesWithText("Für die Kamera das Plus gedrückt halten.")
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }

    @Test
    fun detailEntryPreselectsTrain_andSubsequentPlusEntryClearsPreselection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("trainsammler.db")
        val container = AppContainer(context)
        appContainer = container
        runBlocking {
            container.spottingRepository.ensureSeeded()
            container.trainDexPreferencesStore.setViewMode(TrainDexViewMode.GRID)
        }

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false, designTokens = container.designTokens) {
                TrainSammlerApp(appContainer = container)
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("50 Züge").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. In Detailansicht von Intercity 1 wechseln -> „Sichtung erfassen“ startet mit Vorauswahl
        composeRule.onNodeWithText("Intercity 1", useUnmergedTree = true).performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Vmax", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val detailScroll = composeRule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        detailScroll.performScrollToNode(hasText("Sichtung erfassen"))
        composeRule.onNodeWithText("Sichtung erfassen").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Intercity 1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Intercity 1").assertIsDisplayed()

        // 2. Zurück -> Zurück zum Train-Dex -> Kurztipp auf + -> „Später bestimmen“ -> keine alte Vorauswahl
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Vmax", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("50 Züge").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithContentDescription("Sichtung erfassen").performClick()
        composeRule.onNodeWithText("Neue Sichtung").assertIsDisplayed()
        composeRule.onNodeWithText("Zug auswählen").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Baureihe auswählen").fetchSemanticsNodes().isNotEmpty()
        }
        // TrainPicker öffnet sich ohne vorausgewähltes Intercity 1 -> Schließen -> „Baureihe auswählen“-Button sichtbar
        composeRule.onNodeWithContentDescription("Schließen").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Baureihe auswählen").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "Alte Vorauswahl darf beim +-Einstieg nicht übernommen werden",
            composeRule.onAllNodesWithText("Intercity 1").fetchSemanticsNodes().isEmpty(),
        )
    }
}
