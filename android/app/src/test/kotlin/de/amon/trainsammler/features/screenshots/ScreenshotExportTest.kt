package de.amon.trainsammler.features.screenshots

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.app.AppContainer
import de.amon.trainsammler.app.TrainSammlerApp
import de.amon.trainsammler.data.preferences.TrainDexViewMode
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.DesignTokensDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.search.TrainSortOption
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentificationResult
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.stats.CollectionProgressCalculator
import de.amon.trainsammler.features.catalog.CatalogScreenContent
import de.amon.trainsammler.features.catalog.CatalogUiState
import de.amon.trainsammler.features.catalog.TrainCoverSource
import de.amon.trainsammler.features.catalog.TrainDexItemUiModel
import de.amon.trainsammler.features.detail.DetailGalleryItem
import de.amon.trainsammler.features.detail.DetailSpottingItem
import de.amon.trainsammler.features.detail.TrainDetailScreenContent
import de.amon.trainsammler.features.detail.TrainDetailUiState
import de.amon.trainsammler.features.logbook.DraftPhotoState
import de.amon.trainsammler.features.logbook.LogbookDaySection
import de.amon.trainsammler.features.logbook.LogbookEntryItem
import de.amon.trainsammler.features.logbook.LogbookEntryStatus
import de.amon.trainsammler.features.logbook.LogbookFilter
import de.amon.trainsammler.features.logbook.LogbookScreenContent
import de.amon.trainsammler.features.logbook.LogbookUiState
import de.amon.trainsammler.features.logbook.SpottingDetailScreenContent
import de.amon.trainsammler.features.logbook.SpottingDetailUiState
import de.amon.trainsammler.features.logbook.SpottingEditDraft
import de.amon.trainsammler.features.spotting.LocationStatusKind
import de.amon.trainsammler.features.spotting.QuickSpotBottomSheetContent
import de.amon.trainsammler.features.spotting.SpottingScreenContent
import de.amon.trainsammler.features.spotting.SpottingUiState
import de.amon.trainsammler.generatedSharedAssetsDir
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Opt-in Screenshot-Export über Robolectric Native Graphics (`Canvas` Software-Rendering auf der
 * echten Android-Compose-View-Hierarchie).
 * Hinweis: `captureToImage()` läuft in Robolectric 4.16.1 gegen ein `WindowCapture.forceRedraw()`
 * Timeout (2000 ms); das direkte Zeichnen von `view.rootView` in ein ARGB_8888-Bitmap nutzt
 * Robolectrics native Skia-Graphics-Engine ohne Emulator oder Zusatz-Dependencies.
 *
 * Wird im Standard-Testlauf / CI automatisch übersprungen, solange
 * `-Dtrainsammler.exportScreenshotsDir=/pfad/zum/ordner` nicht gesetzt ist.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotExportTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var outputDir: File
    private lateinit var designTokens: DesignTokensDto
    private lateinit var trains: List<CatalogTrain>
    private lateinit var spottedIds: Set<String>
    private lateinit var catalogStateGrid: CatalogUiState.Ready
    private lateinit var detailState: TrainDetailUiState.Ready
    private var appContainer: AppContainer? = null

    @Before
    fun setUp() {
        val exportPath = System.getProperty("trainsammler.exportScreenshotsDir").orEmpty()
        assumeTrue(
            "Screenshot-Export deaktiviert (aktiviere mit -Dtrainsammler.exportScreenshotsDir=...)",
            exportPath.isNotBlank(),
        )
        outputDir = File(exportPath).apply { mkdirs() }

        val loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
        val bundle = loader.validateAllResources()
        designTokens = bundle.designTokens
        val repo = SharedCatalogRepository(loader = loader, ioDispatcher = Dispatchers.Unconfined)
        val snapshot = runBlocking { repo.loadCatalogSnapshot() }
        trains = snapshot.trains.filter { it.catalogId != snapshot.legacy423430CatalogId }

        spottedIds = trains
            .filter {
                it.catalogId in setOf("ice_3neo", "ice_1", "ice_4", "ice_t", "s_bahn_br423") ||
                    it.rarity == RarityTier.LEGENDARY
            }
            .map { it.catalogId }
            .toSet()

        val items = trains.map { train ->
            val spotted = train.catalogId in spottedIds
            TrainDexItemUiModel(
                train = train,
                isSpotted = spotted,
                spotCount = if (spotted) 2 else 0,
                coverSource = TrainCoverSource.CatalogPhoto(train.primaryPhoto),
            )
        }

        catalogStateGrid = CatalogUiState.Ready(
            allTrains = trains,
            summary = snapshot.summary,
            progress = CollectionProgressCalculator.calculate(trains, spottedIds, null),
            visibleItems = items,
            selectedCategory = null,
            onlyUnspotted = false,
            isSearchExpanded = false,
            searchQuery = "",
            sortOption = TrainSortOption.SERIES,
            viewMode = TrainDexViewMode.GRID,
        )

        val detailTrain = trains.firstOrNull { it.catalogId == "ice_3neo" } ?: trains.first()
        val gallery = detailTrain.galleryPhotos.ifEmpty { listOf(detailTrain.primaryPhoto) }
        detailState = TrainDetailUiState.Ready(
            train = detailTrain,
            galleryItems = gallery.map { DetailGalleryItem.CatalogPhoto(it) },
            isSpotted = true,
            spotCount = 2,
            uniqueTzUnits = listOf("8012", "8005"),
            spottings = listOf(
                DetailSpottingItem(
                    id = "11111111-1111-4111-8111-111111111111",
                    spottedAtEpochMs = 1_735_000_000_000L,
                    stationOrLocationName = "Frankfurt (Main) Hbf",
                    normalizedTz = "8012",
                    notes = "Doppeltraktion auf Gleis 8",
                    earnedXp = 175,
                    photoFile = null,
                    isCustomCover = false,
                ),
            ),
            customCoverSpottingId = null,
        )
    }

    @After
    fun tearDown() {
        val container = appContainer ?: return
        val ctx = ApplicationProvider.getApplicationContext<Context>()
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
        ctx.deleteDatabase("trainsammler.db")
        appContainer = null
    }

    private fun saveViewBitmap(fileName: String, view: View) {
        val bitmap = composeRule.runOnIdle {
            val root = view.rootView
            val width = root.width.coerceAtLeast(1)
            val height = root.height.coerceAtLeast(1)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bmp ->
                val canvas = Canvas(bmp)
                root.draw(canvas)
            }
        }
        assertTrue("Bitmap für $fileName hat ungültige Größe", bitmap.width > 100 && bitmap.height > 100)
        val target = File(outputDir, fileName)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun captureCatalog(
        fileName: String,
        state: CatalogUiState,
        darkTheme: Boolean,
        fontScale: Float = 1f,
    ) {
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
            ) {
                TrainSammlerTheme(darkTheme = darkTheme, designTokens = designTokens) {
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
        saveViewBitmap(fileName, requireNotNull(hostView))
    }

    @Test
    fun exportGridLight() = captureCatalog("grid_light.png", catalogStateGrid, darkTheme = false)

    @Test
    fun exportListLight() = captureCatalog(
        "list_light.png",
        catalogStateGrid.copy(viewMode = TrainDexViewMode.TICKET_LIST),
        darkTheme = false,
    )

    @Test
    fun exportGridDark() = captureCatalog("grid_dark.png", catalogStateGrid, darkTheme = true)

    @Test
    fun exportListDark() = captureCatalog(
        "list_dark.png",
        catalogStateGrid.copy(viewMode = TrainDexViewMode.TICKET_LIST),
        darkTheme = true,
    )

    @Test
    fun exportEmptyState() = captureCatalog(
        "empty_state.png",
        catalogStateGrid.copy(
            progress = CollectionProgressCalculator.calculate(
                activeTrains = trains,
                spottedCatalogIds = spottedIds,
                category = TrainCategory.SPECIAL,
            ),
            visibleItems = emptyList(),
            selectedCategory = TrainCategory.SPECIAL,
            onlyUnspotted = true,
            searchQuery = "TGV",
        ),
        darkTheme = false,
    )

    @Test
    fun exportLargeFont() = captureCatalog(
        "large_font.png",
        catalogStateGrid,
        darkTheme = false,
        fontScale = 1.6f,
    )

    @Test
    fun exportDetailLight() {
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                TrainDetailScreenContent(
                    state = detailState,
                    onNavigateBack = {},
                    onSpotTrain = {},
                )
            }
        }
        composeRule.waitForIdle()
        saveViewBitmap("detail_light.png", requireNotNull(hostView))
    }

    @Test
    fun exportDetailDark() {
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = true, designTokens = designTokens) {
                TrainDetailScreenContent(
                    state = detailState,
                    onNavigateBack = {},
                    onSpotTrain = {},
                )
            }
        }
        composeRule.waitForIdle()
        saveViewBitmap("detail_dark.png", requireNotNull(hostView))
    }

    @Test
    fun exportGalleryAttribution() {
        var hostView: View? = null
        val catalogPhoto = (detailState.galleryItems.first() as DetailGalleryItem.CatalogPhoto).photo
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                de.amon.trainsammler.features.detail.PhotoAttributionSheetContent(
                    photo = catalogPhoto,
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        saveViewBitmap("gallery_attribution.png", requireNotNull(hostView))
    }

    private fun captureFullAppShell(
        fileName: String,
        viewMode: TrainDexViewMode,
        darkTheme: Boolean,
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("trainsammler.db")
        val container = AppContainer(context)
        appContainer = container

        runBlocking {
            container.spottingRepository.ensureSeeded()
            container.trainDexPreferencesStore.setViewMode(viewMode)
            var offset = 0L
            for (catalogId in spottedIds) {
                container.spottingRepository.saveSpotting(
                    CreateSpottingRequest(
                        trainCatalogId = catalogId,
                        spottedAtEpochMs = 1_735_000_000_000L + offset,
                        stationOrLocationName = "Frankfurt (Main) Hbf",
                    ),
                )
                offset += 1_000L
            }
        }

        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = darkTheme, designTokens = designTokens) {
                TrainSammlerApp(appContainer = container)
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule
                .onAllNodesWithText("50 Züge")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.waitForIdle()
        Thread.sleep(150L)
        composeRule.waitForIdle()
        saveViewBitmap(fileName, requireNotNull(hostView))
    }

    @Test
    fun exportFullAppGridLight() = captureFullAppShell(
        fileName = "app_full_grid_light.png",
        viewMode = TrainDexViewMode.GRID,
        darkTheme = false,
    )

    @Test
    fun exportFullAppGridDark() = captureFullAppShell(
        fileName = "app_full_grid_dark.png",
        viewMode = TrainDexViewMode.GRID,
        darkTheme = true,
    )

    @Test
    fun exportFullAppListLight() = captureFullAppShell(
        fileName = "app_full_list_light.png",
        viewMode = TrainDexViewMode.TICKET_LIST,
        darkTheme = false,
    )

    @Test
    fun exportFullAppListDark() = captureFullAppShell(
        fileName = "app_full_list_dark.png",
        viewMode = TrainDexViewMode.TICKET_LIST,
        darkTheme = true,
    )

    // -------------------------------------------------------------------------
    // WP6b Screenshots (11 Pflichtansichten)
    // -------------------------------------------------------------------------

    private fun createSamplePhotoFile(): File {
        val sampleFile = File(outputDir, "_sample_spot_photo.tmp.jpg")
        val assetSource = File(generatedSharedAssetsDir(), "assets/trains/ice_3neo.jpg")
        if (assetSource.isFile) {
            assetSource.copyTo(sampleFile, overwrite = true)
        } else {
            val bmp = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(android.graphics.Color.rgb(34, 62, 96))
            FileOutputStream(sampleFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bmp.recycle()
        }
        return sampleFile
    }

    private fun sampleWp6bLogbookReadyState(
        photoFile: File?,
        filter: LogbookFilter = LogbookFilter.ALL,
    ): LogbookUiState.Ready {
        val ice3Neo = trains.firstOrNull { it.catalogId == "ice_3neo" } ?: trains.first()
        val ice4 = trains.firstOrNull { it.catalogId == "ice_4" } ?: trains.first()
        val br423 = trains.firstOrNull { it.catalogId == "s_bahn_br423" } ?: trains.first()
        val today = LocalDate.now()

        val entry1 = LogbookEntryItem(
            id = "11111111-1111-4111-8111-111111111111",
            trainCatalogId = ice3Neo.catalogId,
            train = ice3Neo,
            status = LogbookEntryStatus.REGULAR,
            title = ice3Neo.displayTitle,
            seriesCode = ice3Neo.seriesCode,
            rarity = ice3Neo.rarity,
            category = ice3Neo.category,
            spottedAtEpochMs = System.currentTimeMillis() - 1_200_000L,
            dayKey = today,
            stationOrLocationName = "Frankfurt (Main) Hbf",
            latitude = 50.1071,
            longitude = 8.6638,
            normalizedTz = "8012",
            rawTzNumber = "8012",
            notes = "Doppeltraktion auf Gleis 8 im Abendlicht.",
            photoFile = photoFile,
            hasMissingOrInvalidPhoto = false,
            earnedXp = 225,
            isCustomCover = photoFile != null,
        )
        val entry2 = LogbookEntryItem(
            id = "22222222-2222-4222-8222-222222222222",
            trainCatalogId = null,
            train = null,
            status = LogbookEntryStatus.UNIDENTIFIED,
            title = "Unbestimmt",
            seriesCode = null,
            rarity = null,
            category = null,
            spottedAtEpochMs = System.currentTimeMillis() - 7_200_000L,
            dayKey = today,
            stationOrLocationName = "Köln Messe/Deutz",
            latitude = null,
            longitude = null,
            normalizedTz = null,
            rawTzNumber = null,
            notes = "Schnelle Vorbeifahrt — Baureihe später prüfen.",
            photoFile = photoFile,
            hasMissingOrInvalidPhoto = false,
            earnedXp = 0,
            isCustomCover = false,
        )
        val entry3 = LogbookEntryItem(
            id = "33333333-3333-4333-8333-333333333333",
            trainCatalogId = ice4.catalogId,
            train = ice4,
            status = LogbookEntryStatus.REGULAR,
            title = ice4.displayTitle,
            seriesCode = ice4.seriesCode,
            rarity = ice4.rarity,
            category = ice4.category,
            spottedAtEpochMs = System.currentTimeMillis() - 90_000_000L,
            dayKey = today.minusDays(1),
            stationOrLocationName = "Berlin Hbf (tief)",
            latitude = 52.5251,
            longitude = 13.3694,
            normalizedTz = "9002",
            rawTzNumber = "9002",
            notes = null,
            photoFile = null,
            hasMissingOrInvalidPhoto = false,
            earnedXp = 100,
            isCustomCover = false,
        )
        val entry4 = LogbookEntryItem(
            id = "44444444-4444-4444-8444-444444444444",
            trainCatalogId = "legacy_s_bahn_423_430",
            train = null,
            status = LogbookEntryStatus.LEGACY_AMBIGUOUS,
            title = "BR 423 / 430",
            seriesCode = "BR 423 / 430",
            rarity = RarityTier.COMMON,
            category = br423.category,
            spottedAtEpochMs = System.currentTimeMillis() - 200_000_000L,
            dayKey = today.minusDays(2),
            stationOrLocationName = "München Ost",
            latitude = null,
            longitude = null,
            normalizedTz = null,
            rawTzNumber = null,
            notes = "Importierter Altbestand",
            photoFile = null,
            hasMissingOrInvalidPhoto = false,
            earnedXp = 50,
            isCustomCover = false,
        )

        val sections = if (filter == LogbookFilter.UNIDENTIFIED) {
            listOf(LogbookDaySection(today.toString(), today, "Heute", listOf(entry2)))
        } else {
            listOf(
                LogbookDaySection(today.toString(), today, "Heute", listOf(entry1, entry2)),
                LogbookDaySection(today.minusDays(1).toString(), today.minusDays(1), "Gestern", listOf(entry3)),
                LogbookDaySection(today.minusDays(2).toString(), today.minusDays(2), "Alteinträge", listOf(entry4)),
            )
        }

        return LogbookUiState.Ready(
            sections = sections,
            activeTrains = trains,
            totalCount = 4,
            unidentifiedCount = 1,
            legacyCount = 1,
            selectedFilter = filter,
        )
    }

    private fun sampleWp6bSpottingDetailState(
        photoFile: File?,
        isEditing: Boolean = false,
    ): SpottingDetailUiState.Ready {
        val ice3Neo = trains.firstOrNull { it.catalogId == "ice_3neo" } ?: trains.first()
        val spot = SpottingRecord(
            id = "11111111-1111-4111-8111-111111111111",
            trainCatalogId = ice3Neo.catalogId,
            spottedAtEpochMs = 1_760_000_000_000L,
            tzNumber = "8012",
            latitude = 50.1071,
            longitude = 8.6638,
            stationOrLocationName = "Frankfurt (Main) Hbf",
            notes = "Doppeltraktion auf Gleis 8, sehr klare Sicht.",
            photoFileName = photoFile?.name,
            isPendingIdentification = false,
        )
        return SpottingDetailUiState.Ready(
            spotting = spot,
            train = ice3Neo,
            activeTrains = trains,
            status = LogbookEntryStatus.REGULAR,
            title = ice3Neo.displayTitle,
            seriesCode = ice3Neo.seriesCode,
            earnedXp = 225,
            photoFile = photoFile,
            hasMissingOrInvalidPhoto = false,
            isCustomCover = photoFile != null,
            isCustomCoverReferenceOnTrain = photoFile != null,
            canSetAsCustomCover = photoFile != null,
            isCameraAvailable = true,
            editDraft = if (isEditing) {
                SpottingEditDraft(
                    selectedCatalogId = ice3Neo.catalogId,
                    spottedAtEpochMs = spot.spottedAtEpochMs,
                    stationOrLocationName = "Frankfurt (Main) Hbf",
                    tzNumber = "8012",
                    notes = "Doppeltraktion auf Gleis 8, sehr klare Sicht.",
                    photoState = DraftPhotoState.Keep,
                )
            } else {
                null
            },
        )
    }

    private fun captureLogbook(
        fileName: String,
        state: LogbookUiState.Ready,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
    ) {
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
            ) {
                TrainSammlerTheme(darkTheme = darkTheme, designTokens = designTokens) {
                    LogbookScreenContent(
                        state = state,
                        onSpottingClick = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(100L)
        composeRule.waitForIdle()
        saveViewBitmap(fileName, requireNotNull(hostView))
    }

    @Test
    fun exportWp6bQuickSpotSheet() {
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                QuickSpotBottomSheetContent(
                    onTakePhoto = {},
                    onSelectTrain = {},
                    onPickFromGallery = {},
                    onIdentifyLater = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        saveViewBitmap("quick_spot_sheet.png", requireNotNull(hostView))
    }

    @Test
    fun exportWp6bSpottingWithPhoto() {
        val photo = createSamplePhotoFile()
        val ice3Neo = trains.firstOrNull { it.catalogId == "ice_3neo" } ?: trains.first()
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                SpottingScreenContent(
                    state = SpottingUiState(
                        isLoadingCatalog = false,
                        isCameraAvailable = true,
                        draftPhotoPath = photo.absolutePath,
                        selectedTrain = ice3Neo,
                        stationName = "Frankfurt (Main) Hbf",
                        latitude = 50.1071,
                        longitude = 8.6638,
                        locationStatus = LocationStatusKind.SUCCESS,
                        tzNumber = "8012",
                        notes = "Abendlicht am Bahnsteig 9.",
                        spottedAtEpochMs = 1_760_000_000_000L,
                        expectedReward = IdentificationResult(
                            isFirstCatch = true,
                            isNewTzUnit = true,
                            earnedPoints = 225,
                        ),
                        canSave = true,
                    ),
                    onNavigateBack = {},
                    onTakePhoto = {},
                    onPickFromGallery = {},
                    onRemovePhoto = {},
                    onOpenTrainPicker = {},
                    onSelectUnidentified = {},
                    onStationNameChanged = {},
                    onRequestGps = {},
                    onSpottedAtChanged = {},
                    onTzNumberChanged = {},
                    onNotesChanged = {},
                    onSave = {},
                    onRetryLoadCatalog = {},
                )
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(100L)
        composeRule.waitForIdle()
        saveViewBitmap("spotting_with_photo.png", requireNotNull(hostView))
        photo.delete()
    }

    @Test
    fun exportWp6bSpottingWithoutPhoto() {
        val ice4 = trains.firstOrNull { it.catalogId == "ice_4" } ?: trains.first()
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                SpottingScreenContent(
                    state = SpottingUiState(
                        isLoadingCatalog = false,
                        isCameraAvailable = true,
                        selectedTrain = ice4,
                        stationName = "München Hbf",
                        spottedAtEpochMs = 1_760_000_000_000L,
                        expectedReward = IdentificationResult(
                            isFirstCatch = false,
                            isNewTzUnit = false,
                            earnedPoints = 100,
                        ),
                        canSave = true,
                    ),
                    onNavigateBack = {},
                    onTakePhoto = {},
                    onPickFromGallery = {},
                    onRemovePhoto = {},
                    onOpenTrainPicker = {},
                    onSelectUnidentified = {},
                    onStationNameChanged = {},
                    onRequestGps = {},
                    onSpottedAtChanged = {},
                    onTzNumberChanged = {},
                    onNotesChanged = {},
                    onSave = {},
                    onRetryLoadCatalog = {},
                )
            }
        }
        composeRule.waitForIdle()
        saveViewBitmap("spotting_without_photo.png", requireNotNull(hostView))
    }

    @Test
    fun exportWp6bSpottingUnidentified() {
        val photo = createSamplePhotoFile()
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                SpottingScreenContent(
                    state = SpottingUiState(
                        isLoadingCatalog = false,
                        isCameraAvailable = true,
                        draftPhotoPath = photo.absolutePath,
                        isUnidentified = true,
                        stationName = "Köln Hbf",
                        notes = "Schnelle Vorbeifahrt auf Gleis 3.",
                        spottedAtEpochMs = 1_760_000_000_000L,
                        canSave = true,
                    ),
                    onNavigateBack = {},
                    onTakePhoto = {},
                    onPickFromGallery = {},
                    onRemovePhoto = {},
                    onOpenTrainPicker = {},
                    onSelectUnidentified = {},
                    onStationNameChanged = {},
                    onRequestGps = {},
                    onSpottedAtChanged = {},
                    onTzNumberChanged = {},
                    onNotesChanged = {},
                    onSave = {},
                    onRetryLoadCatalog = {},
                )
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(100L)
        composeRule.waitForIdle()
        saveViewBitmap("spotting_unidentified.png", requireNotNull(hostView))
        photo.delete()
    }

    @Test
    fun exportWp6bLogbookList() {
        val photo = createSamplePhotoFile()
        captureLogbook("logbook_list.png", sampleWp6bLogbookReadyState(photo))
        photo.delete()
    }

    @Test
    fun exportWp6bLogbookFilterUnidentified() {
        val photo = createSamplePhotoFile()
        captureLogbook(
            "logbook_filter_unidentified.png",
            sampleWp6bLogbookReadyState(photo, filter = LogbookFilter.UNIDENTIFIED),
        )
        photo.delete()
    }

    @Test
    fun exportWp6bLogbookEmpty() = captureLogbook(
        "logbook_empty.png",
        LogbookUiState.Ready(
            sections = emptyList(),
            activeTrains = trains,
            totalCount = 0,
            unidentifiedCount = 0,
            legacyCount = 0,
        ),
    )

    @Test
    fun exportWp6bLogbookDark() {
        val photo = createSamplePhotoFile()
        captureLogbook("logbook_dark.png", sampleWp6bLogbookReadyState(photo), darkTheme = true)
        photo.delete()
    }

    @Test
    fun exportWp6bLogbookLargeFont() {
        val photo = createSamplePhotoFile()
        captureLogbook(
            "logbook_large_font.png",
            sampleWp6bLogbookReadyState(photo),
            darkTheme = false,
            fontScale = 1.6f,
        )
        photo.delete()
    }

    @Test
    fun exportWp6bSpottingDetail() {
        val photo = createSamplePhotoFile()
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                SpottingDetailScreenContent(
                    state = sampleWp6bSpottingDetailState(photo, isEditing = false),
                    onNavigateBack = {},
                )
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(100L)
        composeRule.waitForIdle()
        saveViewBitmap("spotting_detail.png", requireNotNull(hostView))
        photo.delete()
    }

    @Test
    fun exportWp6bSpottingEdit() {
        val photo = createSamplePhotoFile()
        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            TrainSammlerTheme(darkTheme = false, designTokens = designTokens) {
                SpottingDetailScreenContent(
                    state = sampleWp6bSpottingDetailState(photo, isEditing = true),
                    onNavigateBack = {},
                )
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(100L)
        composeRule.waitForIdle()
        saveViewBitmap("spotting_edit.png", requireNotNull(hostView))
        photo.delete()
    }
}
