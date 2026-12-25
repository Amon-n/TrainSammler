package de.amon.trainsammler

import de.amon.trainsammler.data.shared.SharedAssetSource
import java.io.File

internal class FileSystemSharedAssetSource(
    private val rootDir: File,
) : SharedAssetSource {
    override fun readText(relativePath: String): String =
        rootDir.resolve(relativePath).readText(Charsets.UTF_8)

    override fun exists(relativePath: String): Boolean =
        rootDir.resolve(relativePath).isFile
}

internal class OverlaySharedAssetSource(
    private val delegate: SharedAssetSource,
    private val overrides: Map<String, String?> = emptyMap(),
) : SharedAssetSource {
    override fun readText(relativePath: String): String {
        if (relativePath in overrides) {
            return overrides[relativePath]
                ?: throw IllegalStateException("Test-Override: Asset fehlt ($relativePath)")
        }
        return delegate.readText(relativePath)
    }

    override fun exists(relativePath: String): Boolean {
        if (relativePath in overrides) {
            return overrides[relativePath] != null
        }
        return delegate.exists(relativePath)
    }
}

internal fun generatedSharedAssetsDir(): File {
    val path = requireNotNull(System.getProperty("trainsammler.generatedSharedAssetsDir")) {
        "System-Property 'trainsammler.generatedSharedAssetsDir' fehlt."
    }
    return File(path).also {
        require(it.isDirectory) { "Generiertes Asset-Verzeichnis existiert nicht: ${it.absolutePath}" }
    }
}

internal fun sharedRepoDir(): File {
    val path = requireNotNull(System.getProperty("trainsammler.sharedRepoDir")) {
        "System-Property 'trainsammler.sharedRepoDir' fehlt."
    }
    return File(path).also {
        require(it.isDirectory) { "Shared-Repository-Verzeichnis existiert nicht: ${it.absolutePath}" }
    }
}
