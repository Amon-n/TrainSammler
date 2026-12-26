package de.amon.trainsammler.golden

import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.ValidatedSharedBundle
import de.amon.trainsammler.generatedSharedAssetsDir
import de.amon.trainsammler.sharedRepoDir
import java.io.File
import java.time.Instant
import java.util.Base64
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Gemeinsamer Loader für die plattformübergreifenden Golden Test Fixtures unter `shared/fixtures/`.
 * Erwartete Werte werden ausschließlich zur Laufzeit aus den Fixture-JSON-Dateien gelesen — niemals hartcodiert.
 */
internal object GoldenFixtureSupport {
    val json: Json = Json {
        ignoreUnknownKeys = true
    }

    fun sharedRoot(): File = sharedRepoDir()

    fun generatedAssetsRoot(): File = generatedSharedAssetsDir()

    fun fixtureFile(relativePath: String): File {
        val trimmed = relativePath.removePrefix("shared/")
        val file = sharedRoot().resolve(trimmed)
        require(file.isFile) {
            "Golden-Fixture-Datei nicht gefunden: $relativePath (aufgelöst: ${file.absolutePath})"
        }
        return file
    }

    fun readText(relativePath: String): String =
        fixtureFile(relativePath).readText(Charsets.UTF_8)

    fun readBytes(relativePath: String): ByteArray =
        fixtureFile(relativePath).readBytes()

    inline fun <reified T> loadJson(relativePath: String): T =
        json.decodeFromString<T>(readText(relativePath))

    fun loadJsonObject(relativePath: String): JsonObject =
        json.decodeFromString<JsonObject>(readText(relativePath))

    fun loadSharedBundle(): ValidatedSharedBundle =
        SharedResourceLoader(FileSystemSharedAssetSource(generatedAssetsRoot())).validateAllResources()

    fun loadSharedBundleFromRepo(): ValidatedSharedBundle =
        SharedResourceLoader(FileSystemSharedAssetSource(sharedRoot())).validateAllResources()

    fun parseIso8601EpochMs(raw: String): Long =
        Instant.parse(raw).toEpochMilli()

    fun normalizeUuid(raw: String): String =
        UUID.fromString(raw.trim()).toString().lowercase(Locale.ROOT)

    /**
     * Minimales gültiges JPEG (identisch zu den synthetischen Fotos in `g12_v2_backup_roundtrip.json`),
     * damit `PhotoFileStore`-Tests echte JPEG-Header (`FF D8 FF`) schreiben und verifizieren können.
     */
    fun minimalValidJpegBytes(): ByteArray = Base64.getDecoder().decode(
        "/9j/4AAQSkZJRgABAQAASABIAAD/4QBMRXhpZgAATU0AKgAAAAgAAYdpAAQAAAABAAAAGgAAAAAAA6ABAAMAAAABAAEAAKAC" +
            "AAQAAAABAAAAAqADAAQAAAABAAAAAgAAAAD/7QA4UGhvdG9zaG9wIDMuMAA4QklNBAQAAAAAAAA4QklNBCUAAAAAABDU" +
            "HYzZjwCyBOmACZjs+EJ+/8AAEQgAAgACAwEiAAIRAQMRAf/EAB8AAAEFAQEBAQEBAAAAAAAAAAABAgMEBQYHCAkKC//E" +
            "ALUQAAIBAwMCBAMFBQQEAAABfQECAwAEEQUSITFBBhNRYQcicRQygZGhCCNCscEVUtHwJDNicoIJChYXGBkaJSYnKCkq" +
            "NDU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6g4SFhoeIiYqSk5SVlpeYmZqio6Slpqeoqaqys7S1" +
            "tre4ubrCw8TFxsfIycrS09TV1tfY2drh4uPk5ebn6Onq8fLz9PX29/j5+v/EAB8BAAMBAQEBAQEBAQEAAAAAAAABAgME" +
            "BQYHCAkKC//EALURAAIBAgQEAwQHBQQEAAECdwABAgMRBAUhMQYSQVEHYXETIjKBCBRCkaGxwQkjM1LwFWJy0QoWJDTh" +
            "JfEXGBkaJicoKSo1Njc4OTpDREVGR0hJSlNUVVZXWFlaY2RlZmdoaWpzdHV2d3h5eoKDhIWGh4iJipKTlJWWl5iZmqKj" +
            "pKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uLj5OXm5+jp6vLz9PX29/j5+v/bAEMABgYGBgYGCgYGCg4K" +
            "CgoOEg4ODg4SFxISEhISFxwXFxcXFxccHBwcHBwcHCIiIiIiIicnJycnLCwsLCwsLCwsLP/bAEMBBwcHCwoLEwoKEy4f" +
            "Gh8uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLi4uLv/dAAQAAf/aAAwDAQACEQMR" +
            "AD8A82ooor54/oQ//9k=",
    )
}
