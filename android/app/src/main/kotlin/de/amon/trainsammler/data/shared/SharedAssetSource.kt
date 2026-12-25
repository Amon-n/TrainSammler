package de.amon.trainsammler.data.shared

import android.content.res.AssetManager

/**
 * Plattformneutrale Quelle für die deterministisch aus `shared/` eingebundenen Produktressourcen.
 * Ermöglicht direkte JVM-Unit-Tests ohne Android-Framework-Abhängigkeit.
 */
interface SharedAssetSource {
    fun readText(relativePath: String): String
    fun exists(relativePath: String): Boolean
}

class AndroidAssetSource(
    private val assetManager: AssetManager,
    private val rootPrefix: String = "shared",
) : SharedAssetSource {
    private val cachedFilesByDir = HashMap<String, Set<String>>()

    private fun fullPath(relativePath: String): String {
        val clean = relativePath.trimStart('/')
        return "$rootPrefix/$clean"
    }

    override fun readText(relativePath: String): String {
        val path = fullPath(relativePath)
        return assetManager.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    override fun exists(relativePath: String): Boolean {
        val path = fullPath(relativePath)
        val slash = path.lastIndexOf('/')
        val dir = if (slash >= 0) path.substring(0, slash) else ""
        val name = if (slash >= 0) path.substring(slash + 1) else path
        val files = synchronized(cachedFilesByDir) {
            cachedFilesByDir.getOrPut(dir) {
                assetManager.list(dir)?.toSet().orEmpty()
            }
        }
        return name in files
    }
}
