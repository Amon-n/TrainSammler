package de.amon.trainsammler.features.logbook

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.spotting.SpottingRecord
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class LogbookAndDetailComposeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrain(): CatalogTrain = CatalogTrain(
        catalogId = "ice_3neo",
        seriesCode = "BR 408",
        commercialName = "ICE 3neo",
        displayTitle = "ICE 3neo",
        designation = "Velaro MS",
        rarity = RarityTier.RARE,
        category = TrainCategory.HIGH_SPEED,
        propulsion = PropulsionType.ELECTRIC,
        isDieselMultipleUnit = false,
        maxSpeedKmH = 320,
        manufacturer = "Siemens Mobility",
        builtFromYear = 2022,
        overviewDescription = "Moderner Mehrsystem-Hochgeschwindigkeitszug.",
        primaryPhoto = TrainPhoto(
            assetName = "ice_3neo",
            filename = "ice_3neo.jpg",
            assetPath = "file:///android_asset/shared/assets/trains/ice_3neo.jpg",
            focalPoint = FocalPoint.Center,
            label = "ICE 3neo",
            photographer = "Test",
            license = "CC BY-SA 4.0",
        ),
        operators = listOf("DB Fernverkehr"),
    )

    @Test
    fun logbook_showsFilterCountsAndTriggersIdentifyAction() {
        val train = sampleTrain()
        var selectedFilter: LogbookFilter? = null
        var identifyRequestedFor: String? = null
        var clickedId: String? = null

        val regularEntry = LogbookEntryItem(
            id = "11111111-1111-4111-8111-111111111111",
            trainCatalogId = train.catalogId,
            train = train,
            status = LogbookEntryStatus.REGULAR,
            title = train.displayTitle,
            seriesCode = train.seriesCode,
            rarity = train.rarity,
            category = train.category,
            spottedAtEpochMs = 1_760_000_000_000L,
            dayKey = LocalDate.of(2026, 12, 30),
            stationOrLocationName = "Frankfurt Hbf",
            latitude = null,
            longitude = null,
            normalizedTz = "8012",
            rawTzNumber = "8012",
            notes = "Gleis 8",
            photoFile = null,
            hasMissingOrInvalidPhoto = false,
            earnedXp = 175,
            isCustomCover = false,
        )
        val openEntry = LogbookEntryItem(
            id = "22222222-2222-4222-8222-222222222222",
            trainCatalogId = null,
            train = null,
            status = LogbookEntryStatus.UNIDENTIFIED,
            title = "Unbestimmt",
            seriesCode = null,
            rarity = null,
            category = null,
            spottedAtEpochMs = 1_759_900_000_000L,
            dayKey = LocalDate.of(2026, 12, 29),
            stationOrLocationName = "Köln Hbf",
            latitude = null,
            longitude = null,
            normalizedTz = null,
            rawTzNumber = null,
            notes = "Offene Sichtung",
            photoFile = null,
            hasMissingOrInvalidPhoto = false,
            earnedXp = 0,
            isCustomCover = false,
        )

        val state = LogbookUiState.Ready(
            sections = listOf(
                LogbookDaySection("2026-12-30", LocalDate.of(2026, 12, 30), "Heute", listOf(regularEntry)),
                LogbookDaySection("2026-12-29", LocalDate.of(2026, 12, 29), "Gestern", listOf(openEntry)),
            ),
            activeTrains = listOf(train),
            totalCount = 2,
            unidentifiedCount = 1,
            legacyCount = 0,
        )

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                LogbookScreenContent(
                    state = state,
                    onSpottingClick = { clickedId = it },
                    onFilterSelected = { selectedFilter = it },
                    onRequestIdentify = { identifyRequestedFor = it },
                )
            }
        }

        composeRule.onNodeWithText("Alle (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Unbestimmt (1)").assertIsDisplayed().performClick()
        assertEquals(LogbookFilter.UNIDENTIFIED, selectedFilter)

        composeRule.onNodeWithText("Jetzt bestimmen").assertIsDisplayed().performClick()
        assertEquals(openEntry.id, identifyRequestedFor)

        composeRule.onNodeWithText("ICE 3neo").performClick()
        assertEquals(regularEntry.id, clickedId)
    }

    @Test
    fun spottingDetail_showsDeleteConfirmationWithCustomCoverWarning() {
        val train = sampleTrain()
        var deleteConfirmed = false

        val state = SpottingDetailUiState.Ready(
            spotting = SpottingRecord(
                id = "11111111-1111-4111-8111-111111111111",
                trainCatalogId = train.catalogId,
                spottedAtEpochMs = 1_760_000_000_000L,
                tzNumber = "8012",
                latitude = 50.1071,
                longitude = 8.6638,
                stationOrLocationName = "Frankfurt (Main) Hbf",
                notes = "Gute Lichtstimmung",
                photoFileName = null,
                isPendingIdentification = false,
            ),
            train = train,
            activeTrains = listOf(train),
            status = LogbookEntryStatus.REGULAR,
            title = train.displayTitle,
            seriesCode = train.seriesCode,
            earnedXp = 175,
            photoFile = null,
            hasMissingOrInvalidPhoto = false,
            isCustomCover = true,
            isCustomCoverReferenceOnTrain = true,
            canSetAsCustomCover = true,
            isCameraAvailable = true,
            isDeleteDialogVisible = true,
        )

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                SpottingDetailScreenContent(
                    state = state,
                    onNavigateBack = {},
                    onConfirmDelete = { deleteConfirmed = true },
                )
            }
        }

        composeRule.onNodeWithText("Sichtung löschen?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "persönliches Titelbild der Baureihe",
            substring = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Endgültig löschen").assertIsDisplayed().performClick()
        assertTrue(deleteConfirmed)
    }

    @Test
    fun spottingDetail_rendersReadOnlyDetailsAndTriggersEdit() {
        val train = sampleTrain()
        var editClicked = false

        val state = SpottingDetailUiState.Ready(
            spotting = SpottingRecord(
                id = "11111111-1111-4111-8111-111111111111",
                trainCatalogId = train.catalogId,
                spottedAtEpochMs = 1_760_000_000_000L,
                tzNumber = "8012",
                latitude = 50.1071,
                longitude = 8.6638,
                stationOrLocationName = "Frankfurt (Main) Hbf",
                notes = "Abendlicht am Bahnsteig 9",
                photoFileName = null,
                isPendingIdentification = false,
            ),
            train = train,
            activeTrains = listOf(train),
            status = LogbookEntryStatus.REGULAR,
            title = train.displayTitle,
            seriesCode = train.seriesCode,
            earnedXp = 175,
            photoFile = null,
            hasMissingOrInvalidPhoto = false,
            isCustomCover = false,
            isCustomCoverReferenceOnTrain = false,
            canSetAsCustomCover = false,
            isCameraAvailable = true,
        )

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                SpottingDetailScreenContent(
                    state = state,
                    onNavigateBack = {},
                    onStartEditing = { editClicked = true },
                )
            }
        }

        composeRule.onNodeWithText("ICE 3neo").assertIsDisplayed()
        composeRule.onNodeWithText("Frankfurt (Main) Hbf").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("+175 XP", substring = true).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithContentDescription("Bearbeiten").assertIsDisplayed().performClick()
        assertTrue(editClicked)
    }

    @Test
    fun logbook_withLegacyAmbiguousEntry_showsLegacyFilterChipAnd48dpResolveActionAndQuickPicker() {
        val br423 = sampleTrain().copy(
            catalogId = "s_bahn_br423",
            seriesCode = "BR 423",
            commercialName = "S-Bahn BR 423",
            displayTitle = "S-Bahn BR 423",
            category = TrainCategory.S_BAHN,
        )
        val br430 = sampleTrain().copy(
            catalogId = "s_bahn_br430",
            seriesCode = "BR 430",
            commercialName = "S-Bahn BR 430",
            displayTitle = "S-Bahn BR 430",
            category = TrainCategory.S_BAHN,
        )
        val legacyEntry = LogbookEntryItem(
            id = "44444444-4444-4444-8444-444444444444",
            trainCatalogId = "legacy_s_bahn_423_430",
            train = null,
            status = LogbookEntryStatus.LEGACY_AMBIGUOUS,
            title = "BR 423 / 430",
            seriesCode = "BR 423 / 430",
            rarity = RarityTier.COMMON,
            category = TrainCategory.S_BAHN,
            spottedAtEpochMs = 1_759_800_000_000L,
            dayKey = LocalDate.of(2026, 12, 28),
            stationOrLocationName = "München Ost",
            latitude = null,
            longitude = null,
            normalizedTz = null,
            rawTzNumber = null,
            notes = null,
            photoFile = null,
            hasMissingOrInvalidPhoto = false,
            earnedXp = 50,
            isCustomCover = false,
        )

        var selectedFilter: LogbookFilter? = null
        val state = LogbookUiState.Ready(
            sections = listOf(
                LogbookDaySection("2026-12-28", LocalDate.of(2026, 12, 28), "Alteinträge", listOf(legacyEntry)),
            ),
            activeTrains = listOf(sampleTrain(), br423, br430),
            totalCount = 1,
            unidentifiedCount = 0,
            legacyCount = 1,
            identifyingSpottingId = legacyEntry.id,
        )

        composeRule.setContent {
            TrainSammlerTheme(darkTheme = false) {
                LogbookScreenContent(
                    state = state,
                    onSpottingClick = {},
                    onFilterSelected = { selectedFilter = it },
                )
            }
        }

        composeRule.onNodeWithText("Altbestand (1)").assertIsDisplayed().performClick()
        assertEquals(LogbookFilter.LEGACY, selectedFilter)

        composeRule.onNodeWithText("BR 423 / 430 zuordnen")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Im geöffneten Picker erscheint die Schnellauswahl BR 423 / BR 430 oben
        composeRule.onNodeWithText("BR 423 / 430 klären").assertIsDisplayed()
        composeRule.onNodeWithText("Schnellauswahl BR 423 / BR 430").assertIsDisplayed()
    }
}
