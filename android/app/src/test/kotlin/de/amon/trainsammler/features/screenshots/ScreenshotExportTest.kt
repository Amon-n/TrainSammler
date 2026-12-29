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
import de.amon.trainsammler.domain.stats.CollectionProgressCalculator
import de.amon.trainsammler.features.catalog.CatalogScreenContent
import de.amon.trainsammler.features.catalog.CatalogUiState
import de.amon.trainsammler.features.catalog.TrainCoverSource
import de.amon.trainsammler.features.catalog.TrainDexItemUiModel
import de.amon.trainsammler.features.detail.DetailGalleryItem
import de.amon.trainsammler.features.detail.DetailSpottingItem
import de.amon.trainsammler.features.detail.TrainDetailScreenContent
import de.amon.trainsammler.features.detail.TrainDetailUiState
import de.amon.trainsammler.generatedSharedAssetsDir
import java.io.File
import java.io.FileOutputStream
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
}
