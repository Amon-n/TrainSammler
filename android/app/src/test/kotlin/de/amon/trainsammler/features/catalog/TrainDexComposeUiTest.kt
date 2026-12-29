package de.amon.trainsammler.features.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.data.preferences.TrainDexViewMode
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.search.TrainSortOption
import de.amon.trainsammler.domain.stats.CollectionProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class TrainDexComposeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrain(
        catalogId: String,
        seriesCode: String,
        displayTitle: String,
        rarity: RarityTier,
        category: TrainCategory,
    ): CatalogTrain {
        val photo = TrainPhoto(
            assetName = catalogId,
            filename = "$catalogId.jpg",
            assetPath = "file:///android_asset/shared/assets/trains/$catalogId.jpg",
            focalPoint = FocalPoint.Center,
            label = "Titelbild",
            photographer = "Test Fotograf",
            license = "CC BY-SA 4.0",
        )
        return CatalogTrain(
            catalogId = catalogId,
            seriesCode = seriesCode,
            commercialName = displayTitle,
            displayTitle = displayTitle,
            designation = seriesCode,
            rarity = rarity,
            category = category,
            propulsion = PropulsionType.ELECTRIC,
            isDieselMultipleUnit = false,
            maxSpeedKmH = 300,
            manufacturer = "Siemens",
            builtFromYear = 2022,
            overviewDescription = "Kurzbeschreibung für UI-Tests.",
            primaryPhoto = photo,
            galleryPhotos = listOf(photo),
        )
    }

    private fun sampleReadyState(
        viewMode: TrainDexViewMode = TrainDexViewMode.GRID,
        empty: Boolean = false,
    ): CatalogUiState.Ready {
        val trains = listOf(
            sampleTrain("ice_3neo", "BR 408", "ICE 3neo", RarityTier.UNCOMMON, TrainCategory.HIGH_SPEED),
            sampleTrain("ice_1", "BR 401", "ICE 1", RarityTier.COMMON, TrainCategory.HIGH_SPEED),
            sampleTrain("s_bahn_br423", "BR 423", "S-Bahn München", RarityTier.COMMON, TrainCategory.S_BAHN),
        )
        val items = if (empty) {
            emptyList()
        } else {
            listOf(
                TrainDexItemUiModel(trains[0], isSpotted = true, spotCount = 2, coverSource = TrainCoverSource.CatalogPhoto(trains[0].primaryPhoto)),
                TrainDexItemUiModel(trains[1], isSpotted = false, spotCount = 0, coverSource = TrainCoverSource.CatalogPhoto(trains[1].primaryPhoto)),
                TrainDexItemUiModel(trains[2], isSpotted = true, spotCount = 1, coverSource = TrainCoverSource.CatalogPhoto(trains[2].primaryPhoto)),
            )
        }
        return CatalogUiState.Ready(
            allTrains = trains,
            summary = SharedResourceSummary("2.1", 50, 107, 50, 10, 10),
            progress = CollectionProgress(
                spottedCount = 2,
                totalCount = 3,
                percentage = 66.7,
                percentageInt = 67,
                remainingCount = 1,
                isComplete = false,
            ),
            visibleItems = items,
            selectedCategory = if (empty) TrainCategory.SPECIAL else null,
            onlyUnspotted = empty,
            isSearchExpanded = false,
            searchQuery = if (empty) "Unbekannt" else "",
            sortOption = TrainSortOption.SERIES,
            viewMode = viewMode,
        )
    }

    @Test
    fun gridView_rendersTrainsProgressAndSwitchesToTicketList() {
        var selectedMode: TrainDexViewMode? = null
        var clickedCatalogId: String? = null

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                CatalogScreenContent(
                    state = sampleReadyState(viewMode = TrainDexViewMode.GRID),
                    onTrainClick = { clickedCatalogId = it },
                    onCategorySelected = {},
                    onToggleOnlyUnspotted = {},
                    onSearchExpandedChange = {},
                    onSearchQueryChange = {},
                    onSortOptionSelected = {},
                    onViewModeSelected = { selectedMode = it },
                    onResetFilters = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithText("Train-Dex").assertIsDisplayed()
        composeRule.onNodeWithText("ICE 3neo", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("BR 408", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("3 Züge").assertIsDisplayed()

        // TalkBack-Merged-Semantics auf Sammelkarte prüfen
        val ice3neoCardCd = "ICE 3neo, BR 408, Fernverkehr, Seltenheit Besonders, Entdeckt, 2 Sichtungen"
        composeRule.onNodeWithContentDescription(ice3neoCardCd)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // TalkBack- & Touch-Target-Prüfung (mind. 48dp)
        composeRule.onNodeWithContentDescription("Suchen")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Sortieren")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Fehlt mir")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Rasteransicht")
            .assertIsSelected()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Listenansicht")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(TrainDexViewMode.TICKET_LIST, selectedMode)

        composeRule.onNodeWithContentDescription(ice3neoCardCd).performClick()
        assertEquals("ice_3neo", clickedCatalogId)
    }

    @Test
    fun ticketListView_rendersTicketCardsAndShowsDiscoveryStatusBadges() {
        composeRule.setContent {
            TrainSammlerTheme(darkTheme = true) {
                CatalogScreenContent(
                    state = sampleReadyState(viewMode = TrainDexViewMode.TICKET_LIST),
                    onTrainClick = {},
                    onCategorySelected = {},
                    onToggleOnlyUnspotted = {},
                    onSearchExpandedChange = {},
                    onSearchQueryChange = {},
                    onSortOptionSelected = {},
                    onViewModeSelected = {},
                    onResetFilters = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("Listenansicht").assertIsSelected()
        composeRule.onNodeWithText("ICE 3neo", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("BR 401", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Entdeckt", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty(),
        )
        assertTrue(
            composeRule.onAllNodesWithText("Fehlt", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty(),
        )
    }

    @Test
    fun emptyState_displaysResetActionAndInvokesCallbackWithAccessibleTouchTarget() {
        var resetCalled = false

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                CatalogScreenContent(
                    state = sampleReadyState(empty = true),
                    onTrainClick = {},
                    onCategorySelected = {},
                    onToggleOnlyUnspotted = {},
                    onSearchExpandedChange = {},
                    onSearchQueryChange = {},
                    onSortOptionSelected = {},
                    onViewModeSelected = {},
                    onResetFilters = { resetCalled = true },
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithText("Filter zurücksetzen")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertTrue(resetCalled)
    }

    @Test
    fun specialCategorySelectedOnNarrowViewport_autoScrollsChipIntoViewAndShowsCategoryProgress() {
        val specialTrain = sampleTrain(
            catalogId = "ice_regenbogen",
            seriesCode = "BR 403 (Tz 304)",
            displayTitle = "Regenbogen-ICE",
            rarity = RarityTier.LEGENDARY,
            category = TrainCategory.SPECIAL,
        )
        val state = CatalogUiState.Ready(
            allTrains = listOf(specialTrain),
            summary = SharedResourceSummary("2.1", 50, 107, 240, 5, 14),
            progress = CollectionProgress(
                spottedCount = 1,
                totalCount = 6,
                percentage = 16.67,
                percentageInt = 17,
                remainingCount = 5,
                isComplete = false,
            ),
            visibleItems = emptyList(),
            selectedCategory = TrainCategory.SPECIAL,
            onlyUnspotted = true,
            isSearchExpanded = false,
            searchQuery = "TGV",
            sortOption = TrainSortOption.SERIES,
            viewMode = TrainDexViewMode.GRID,
        )

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                Box(modifier = Modifier.width(360.dp)) {
                    CatalogScreenContent(
                        state = state,
                        onTrainClick = {},
                        onCategorySelected = {},
                        onToggleOnlyUnspotted = {},
                        onSearchExpandedChange = {},
                        onSearchQueryChange = {},
                        onSortOptionSelected = {},
                        onViewModeSelected = {},
                        onResetFilters = {},
                        onRetry = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Spezial").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText("Spezial: 1 von 6 entdeckt").assertIsDisplayed()
    }
}
