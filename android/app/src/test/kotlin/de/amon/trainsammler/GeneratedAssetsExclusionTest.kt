package de.amon.trainsammler

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class GeneratedAssetsExclusionTest {
    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buf = ByteArray(8192)
            var read = stream.read(buf)
            while (read > 0) {
                digest.update(buf, 0, read)
                read = stream.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun generatedAssetsContainOnlyAllowlistedProductionFilesAndMatchSharedSha256() {
        val root = generatedSharedAssetsDir()
        val sharedRoot = sharedRepoDir()

        val actualFiles = root.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toSet()

        val expectedJson = setOf(
            "catalog/trains.json",
            "catalog/photos.json",
            "bingo/incidents.json",
            "rules/gamification.json",
            "design/tokens.json",
        )

        val photosDoc = Json.parseToJsonElement(
            sharedRoot.resolve("catalog/photos.json").readText(Charsets.UTF_8),
        ).jsonObject
        val expectedPhotos = photosDoc.getValue("photos").jsonArray.map { entry ->
            val obj = entry.jsonObject
            val filename = obj.getValue("filename").jsonPrimitive.content
            assertTrue("Nur .jpg erlaubt: $filename", filename.endsWith(".jpg"))
            "assets/trains/$filename"
        }.toSet()

        val expectedAll = expectedJson + expectedPhotos
        assertEquals(
            "Generierte Assets weichen von der dynamischen shared/-Allowlist ab",
            expectedAll,
            actualFiles,
        )

        expectedAll.forEach { rel ->
            val generated = root.resolve(rel)
            val source = sharedRoot.resolve(rel)
            assertTrue("Quelldatei fehlt unter shared/: $rel", source.isFile)
            assertEquals("SHA-256-Abweichung bei $rel", sha256(source), sha256(generated))
        }

        val forbiddenFragments = listOf(
            "fixtures",
            "schemas",
            ".schema.json",
            ".md",
            ".py",
            ".sh",
            ".jks",
            ".keystore",
            ".DS_Store",
        )
        actualFiles.forEach { rel ->
            forbiddenFragments.forEach { forbidden ->
                assertFalse(
                    "Verbotene Datei in Produktions-Assets: $rel",
                    rel.contains(forbidden, ignoreCase = true),
                )
            }
        }
    }
}
