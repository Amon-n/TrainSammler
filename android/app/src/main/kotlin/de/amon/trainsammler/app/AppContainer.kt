package de.amon.trainsammler.app

import android.content.Context
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.AndroidAssetSource
import de.amon.trainsammler.data.shared.DesignTokensDto
import de.amon.trainsammler.data.shared.SharedAssetSource
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.model.SharedResourceSummary

/**
 * Einfache manuelle Dependency Injection ohne Hilt/Dagger.
 * WP5 ergänzt hier Room-Datenbank, `PhotoFileStore` und DataStore Preferences.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val assetSource: SharedAssetSource = AndroidAssetSource(appContext.assets)
    val resourceLoader: SharedResourceLoader = SharedResourceLoader(assetSource)

    // Synchron beim App-Start validiert und gecacht (nur ~60 KB JSON-Dateien).
    private val validatedBundle by lazy { resourceLoader.validateAllResources() }

    val designTokens: DesignTokensDto
        get() = validatedBundle.designTokens

    val summary: SharedResourceSummary
        get() = SharedResourceSummary(
            catalogVersion = validatedBundle.trainCatalog.catalogVersion,
            activeTrainCount = validatedBundle.trainCatalog.trains.size,
            photoCount = validatedBundle.photoCatalog.photos.size,
            bingoIncidentCount = validatedBundle.bingoCatalog.incidents.size,
            rankCount = validatedBundle.gamificationRules.progression.ranks.size,
            achievementCount = validatedBundle.gamificationRules.achievements.size,
        )

    val catalogRepository: SharedCatalogRepository by lazy {
        SharedCatalogRepository(loader = resourceLoader)
    }
}
