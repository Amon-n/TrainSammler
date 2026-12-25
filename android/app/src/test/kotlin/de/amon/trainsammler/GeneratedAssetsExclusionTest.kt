package de.amon.trainsammler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratedAssetsExclusionTest {
    @Test
    fun generatedAssetsContainOnlyAllowlistedProductionFiles() {
        val root = generatedSharedAssetsDir()
        val files = root.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .sorted()
            .toList()

        val expectedJson = setOf(
            "catalog/trains.json",
            "catalog/photos.json",
            "bingo/incidents.json",
            "rules/gamification.json",
            "design/tokens.json",
        )

        expectedJson.forEach { rel ->
            assertTrue("Pflicht-JSON fehlt: $rel", rel in files)
        }

        val jpgFiles = files.filter { it.startsWith("assets/trains/") && it.endsWith(".jpg") }
        assertEquals("Erwartet genau 107 Katalog-JPEGs", 107, jpgFiles.size)
        assertEquals("Erwartet exakt 5 JSONs + 107 JPEGs = 112 Dateien", 112, files.size)

        val forbiddenFragments = listOf("fixtures", "schemas", ".schema.json", ".md", ".py", ".sh", ".jks", ".keystore", ".DS_Store")
        files.forEach { rel ->
            forbiddenFragments.forEach { forbidden ->
                assertFalse("Verbotene Datei in Produktions-Assets: $rel", rel.contains(forbidden, ignoreCase = true))
            }
        }
    }
}
