package de.amon.trainsammler.app

import android.content.Context
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.repository.toSummary
import de.amon.trainsammler.data.shared.AndroidAssetSource
import de.amon.trainsammler.data.shared.DesignTokensDto
import de.amon.trainsammler.data.shared.SharedAssetSource
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.ValidatedSharedBundle
import de.amon.trainsammler.domain.model.SharedResourceSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Einfache manuelle Dependency Injection ohne Hilt/Dagger.
 * WP5 ergänzt hier Room-Datenbank, `PhotoFileStore` und DataStore Preferences.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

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
}
