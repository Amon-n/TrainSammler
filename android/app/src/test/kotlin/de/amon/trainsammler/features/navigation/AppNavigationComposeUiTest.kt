package de.amon.trainsammler.features.navigation

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
class AppNavigationComposeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var appContainer: AppContainer? = null

    @After
    fun tearDown() {
        val container = appContainer ?: return
        val context = ApplicationProvider.getApplicationContext<Context>()
        runCatching {
            runBlocking {
                container.trainDexPreferencesStore.setViewMode(TrainDexViewMode.GRID)
            }
        }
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
    fun fullAppShell_handlesBottomTabsQuickSpotSheetSpottingRouteAndDetailChrome() {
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
            composeRule
                .onAllNodesWithText("50 Züge")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        // Startansicht: Train-Dex ausgewählt + zentraler Signalrot-Plus-Button (>= 56dp)
        composeRule.onNodeWithContentDescription("Sichtung erfassen")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(56.dp)
            .assertHeightIsAtLeast(56.dp)

        // 1. Auf Logbuch wechseln -> echter WP6b-Leerzustand
        composeRule.onNodeWithText("Logbuch").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Noch keine Sichtungen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Noch keine Sichtungen").assertIsDisplayed()

        // 2. Kurztipp auf zentrales Plus öffnet QuickSpotBottomSheet -> „Später bestimmen“ -> SpottingRoute ohne BottomBar
        composeRule.onNodeWithContentDescription("Sichtung erfassen").performClick()
        composeRule.onNodeWithText("Neue Sichtung").assertIsDisplayed()
        composeRule.onNodeWithText("Später bestimmen").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Offen speichern (0 XP)").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "Bottom-Navigation muss auf SpottingRoute ausgeblendet sein",
            composeRule.onAllNodesWithText("DB-Bingo").fetchSemanticsNodes().isEmpty(),
        )

        // Zurück aus SpottingRoute landet wieder sauber auf Logbuch
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Noch keine Sichtungen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(
            hasText("Logbuch") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        ).assertIsSelected()

        // 3. DB-Bingo-Tab weiterhin erreichbar
        composeRule.onNodeWithText("DB-Bingo").performClick()
        composeRule.onNodeWithText("DB-Bingo für ICE- & IC-Fahrten folgt in WP7").assertIsDisplayed()

        // 4. Zurück auf Train-Dex -> Zugdetail blendet Bottom-Navigation aus -> Zurück stellt sie wieder her
        composeRule.onNodeWithText("Train-Dex").performClick()
        composeRule.onNodeWithText("50 Züge").assertIsDisplayed()
        composeRule.onNodeWithText("Intercity 1", useUnmergedTree = true).performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule
                .onAllNodesWithText("Vmax", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertTrue(
            "Bottom-Navigation muss auf TrainDetailRoute ausgeblendet sein",
            composeRule.onAllNodesWithText("DB-Bingo").fetchSemanticsNodes().isEmpty(),
        )

        composeRule.onNodeWithContentDescription("Zurück").performClick()
        composeRule.onNodeWithText("50 Züge").assertIsDisplayed()
        composeRule.onNode(
            hasText("Train-Dex") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        ).assertIsSelected()
    }
}
