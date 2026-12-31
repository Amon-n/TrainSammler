package de.amon.trainsammler.app

import android.content.Context
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.location.AndroidSpottingLocationProvider
import de.amon.trainsammler.data.location.SpottingLocationProviderContract
import de.amon.trainsammler.data.media.AndroidSpottingImageProcessor
import de.amon.trainsammler.data.media.SpottingImageProcessorContract
import de.amon.trainsammler.data.preferences.DataStoreBingoPreferencesStore
import de.amon.trainsammler.data.preferences.DataStoreTrainDexPreferencesStore
import de.amon.trainsammler.data.preferences.TrainDexPreferencesContract
import de.amon.trainsammler.data.repository.BingoRepository
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.repository.SpottingRepository
import de.amon.trainsammler.data.repository.toSummary
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.AndroidAssetSource
import de.amon.trainsammler.data.shared.DesignTokensDto
import de.amon.trainsammler.data.shared.SharedAssetSource
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.ValidatedSharedBundle
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.bingo.BingoGameEngine
import de.amon.trainsammler.domain.bingo.BingoIncident
import de.amon.trainsammler.domain.bingo.BingoPreferencesContract
import de.amon.trainsammler.domain.bingo.BingoRepositoryContract
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Einfache manuelle Dependency Injection ohne Hilt/Dagger.
 * Stellt seit WP5 Room-Datenbank, `PhotoFileStore`, Seeder, Repositories,
 * DataStore-Einstellungen und die Factory für `BingoGameEngine` bereit;
 * seit WP6a zusätzlich `trainDexPreferencesStore`, `applicationScope` und `startupInitializer`.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val applicationScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    val assetSource: SharedAssetSource = AndroidAssetSource(appContext.assets)
    val resourceLoader: SharedResourceLoader = SharedResourceLoader(assetSource)

    // Nur das kleine `tokens.json` (~11 KB) wird synchron für das initiale Theme benötigt.
    val designTokens: DesignTokensDto by lazy { resourceLoader.loadDesignTokens() }

    private val bundleMutex = Mutex()
    private var cachedBundle: ValidatedSharedBundle? = null

    suspend fun getValidatedBundle(): ValidatedSharedBundle = withContext(Dispatchers.IO) {
        bundleMutex.withLock {
            cachedBundle ?: resourceLoader.validateAllResources().also { cachedBundle = it }
        }
    }

    suspend fun loadSummary(): SharedResourceSummary = getValidatedBundle().toSummary()

    val catalogRepository: SharedCatalogRepository by lazy {
        SharedCatalogRepository(
            loader = resourceLoader,
            bundleProvider = ::getValidatedBundle,
        )
    }

    val database: TrainSammlerDatabase by lazy {
        TrainSammlerDatabase.build(appContext)
    }

    val photoFileStore: PhotoFileStore by lazy {
        PhotoFileStore(appContext)
    }

    val imageProcessor: SpottingImageProcessorContract by lazy {
        AndroidSpottingImageProcessor(appContext)
    }

    val locationProvider: SpottingLocationProviderContract by lazy {
        AndroidSpottingLocationProvider(appContext)
    }

    val catalogDataSeeder: CatalogDataSeeder by lazy {
        CatalogDataSeeder(database)
    }

    val spottingRepository: SpottingRepositoryContract by lazy {
        SpottingRepository(
            database = database,
            seeder = catalogDataSeeder,
            photoFileStore = photoFileStore,
            trainCatalogProvider = { getValidatedBundle().trainCatalog },
            gamificationRulesProvider = { getValidatedBundle().gamificationRules },
        )
    }

    val bingoPreferencesStore: BingoPreferencesContract by lazy {
        DataStoreBingoPreferencesStore.create(appContext)
    }

    val bingoRepository: BingoRepositoryContract by lazy {
        BingoRepository(database)
    }

    val trainDexPreferencesStore: TrainDexPreferencesContract by lazy {
        DataStoreTrainDexPreferencesStore.create(appContext)
    }

    val startupInitializer: AppStartupInitializer by lazy {
        AppStartupInitializer(spottingRepository = spottingRepository)
    }

    suspend fun createBingoGameEngine(): BingoGameEngine = withContext(Dispatchers.IO) {
        val bundle = getValidatedBundle()
        val incidents = bundle.bingoCatalog.incidents.map(BingoIncident::fromDto)
        BingoGameEngine(
            catalog = incidents,
            rules = bundle.gamificationRules,
            repository = bingoRepository,
            preferences = bingoPreferencesStore,
        )
    }
}
