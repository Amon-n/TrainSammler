package de.amon.trainsammler.features.detail

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.SpotterFeature
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class TrainDetailComposeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleReadyState(): TrainDetailUiState.Ready {
        val heroPhoto = TrainPhoto(
            assetName = "ice_3neo",
            filename = "ice_3neo.jpg",
            assetPath = "file:///android_asset/shared/assets/trains/ice_3neo.jpg",
            focalPoint = FocalPoint(0.45f, 0.5f),
            label = "Frontansicht",
            photographer = "Max Mustermann",
            license = "CC BY-SA 4.0",
            characteristicDescription = "Markante Frontpartie des ICE 3neo mit seitlicher Hochglanzleiste.",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
            commonsUrl = "https://commons.wikimedia.org/wiki/File:ICE3neo.jpg",
        )
        val sidePhoto = heroPhoto.copy(
            assetName = "ice_3neo_side",
            filename = "ice_3neo_side.jpg",
            label = "Seitenansicht",
        )
        val train = CatalogTrain(
            catalogId = "ice_3neo",
            seriesCode = "BR 408",
            commercialName = "ICE 3neo",
            displayTitle = "ICE 3neo",
            designation = "Siemens Velaro MS",
            rarity = RarityTier.UNCOMMON,
            category = TrainCategory.HIGH_SPEED,
            propulsion = PropulsionType.ELECTRIC,
            isDieselMultipleUnit = false,
            maxSpeedKmH = 300,
            manufacturer = "Siemens Mobility",
            builtFromYear = 2022,
            overviewDescription = "Weiterentwicklung des Velaro D für den internationalen Hochgeschwindigkeitsverkehr.",
            primaryPhoto = heroPhoto,
            regions = listOf("Köln – Frankfurt", "München – Stuttgart"),
            operators = listOf("DB Fernverkehr"),
            galleryPhotos = listOf(heroPhoto, sidePhoto),
            spotterFeatures = listOf(
                SpotterFeature(
                    iconKey = "front",
                    title = "Schmale Scheinwerfer",
                    description = "Neu gestaltete LED-Scheinwerfer und veränderte Bugklappe.",
                ),
            ),
        )
        return TrainDetailUiState.Ready(
            train = train,
            galleryItems = listOf(
                DetailGalleryItem.CatalogPhoto(heroPhoto),
                DetailGalleryItem.CatalogPhoto(sidePhoto),
            ),
            isSpotted = true,
            spotCount = 1,
            uniqueTzUnits = listOf("8012"),
            spottings = listOf(
                DetailSpottingItem(
                    id = "11111111-1111-4111-8111-111111111111",
                    spottedAtEpochMs = 1_700_000_000_000L,
                    stationOrLocationName = "Frankfurt (Main) Hbf",
                    normalizedTz = "8012",
                    notes = "Pünktliche Einfahrt auf Gleis 7",
                    earnedXp = 175,
                    photoFile = null,
                    isCustomCover = false,
                ),
            ),
            customCoverSpottingId = null,
        )
    }

    @Test
    fun detailScreen_rendersSectionsAttributionSheetAndAccessibleControls() {
        var backClicked = false
        var spottedCatalogId: String? = null

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                TrainDetailScreenContent(
                    state = sampleReadyState(),
                    onNavigateBack = { backClicked = true },
                    onSpotTrain = { spottedCatalogId = it },
                )
            }
        }

        // TopBar-Navigation & TalkBack
        composeRule.onNodeWithContentDescription("Zurück")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(backClicked)

        // Hero + Counter + Caption + Header + konsolidiertes Datenblatt ohne redundante Status-Kachel
        composeRule.onNodeWithText("ICE 3neo").assertIsDisplayed()
        composeRule.onNodeWithText("1/2").assertIsDisplayed()
        composeRule.onNodeWithText("Max Mustermann · CC BY-SA 4.0").assertIsDisplayed()
        composeRule.onNodeWithText("300 km/h", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Siemens Mobility", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Status", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )

        // Attributierungs-Sheet öffnen
        composeRule.onNodeWithContentDescription("Bildnachweis und Lizenzdetails anzeigen")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithText("Bildnachweis", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty(),
        )
        composeRule.onNodeWithContentDescription("Schließen")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        // Scrollbare Abschnitte prüfen (VerticalScrollAxisRange selektiert eindeutig die LazyColumn)
        val scrollContainer = composeRule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        scrollContainer.performScrollToNode(hasText("Woran erkenne ich ihn?"))
        composeRule.onNodeWithText("Woran erkenne ich ihn?").assertIsDisplayed()

        scrollContainer.performScrollToNode(hasText("Über diese Baureihe"))
        composeRule.onNodeWithText("Über diese Baureihe").assertIsDisplayed()

        scrollContainer.performScrollToNode(hasText("Typische Einsatzgebiete & Betreiber"))
        composeRule.onNodeWithText("Typische Einsatzgebiete & Betreiber").assertIsDisplayed()

        scrollContainer.performScrollToNode(hasText("Deine Sichtungen"))
        composeRule.onNodeWithText("Deine Sichtungen").assertIsDisplayed()
        composeRule.onNodeWithText("Frankfurt (Main) Hbf").assertIsDisplayed()
        composeRule.onNodeWithText("+175 XP").assertIsDisplayed()

        // WP6b-Aktionsbutton prüfen
        scrollContainer.performScrollToNode(hasText("Sichtung erfassen"))
        composeRule.onNodeWithText("Sichtung erfassen")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals("ice_3neo", spottedCatalogId)
    }
}
