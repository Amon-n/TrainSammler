package de.amon.trainsammler.domain

import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.backup.BackupCompatibilityError
import de.amon.trainsammler.domain.backup.BackupCompatibilityMapper
import de.amon.trainsammler.domain.backup.BingoCellBackupDto
import de.amon.trainsammler.domain.backup.BingoGameBackupDto
import de.amon.trainsammler.domain.backup.ExistingSpottingRef
import de.amon.trainsammler.domain.backup.SpottingBackupDto
import de.amon.trainsammler.domain.backup.TrainSammlerBackupDto
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.generatedSharedAssetsDir
import java.time.Instant
import java.util.Base64
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCompatibilityMapperTest {
    private val loader by lazy { SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir())) }
    private val rules by lazy { loader.loadGamificationRules() }

    private suspend fun loadSnapshot(testScheduler: kotlinx.coroutines.test.TestCoroutineScheduler) =
        SharedCatalogRepository(loader, StandardTestDispatcher(testScheduler)).loadCatalogSnapshot()

    @Test
    fun v1Backup_resolvesLegacySeriesAndPreservesUnlinkedOrphanAs50Xp() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val raw = """
            {
              "schemaVersion": 1,
              "exportedAt": "2026-06-01T10:00:00+02:00",
              "appVersion": "2.0",
              "bingoGames": [],
              "spottings": [
                {
                  "id": "30000000-0000-0000-0000-00000000000A",
                  "spottedAt": "2026-06-01T08:00:00.123Z",
                  "trainSeriesCode": "BR 408",
                  "tzNumber": "Tz 8010",
                  "latitude": 50.9429,
                  "longitude": 6.9589,
                  "photoBase64": "   "
                },
                {
                  "id": "30000000-0000-0000-0000-000000000002",
                  "spottedAt": "2026-06-01T09:00:00Z",
                  "trainSeriesCode": "BR 423 / 430"
                },
                {
                  "id": "30000000-0000-0000-0000-000000000003",
                  "spottedAt": "2026-06-01T09:30:00Z"
                }
              ]
            }
        """.trimIndent()

        val plan = BackupCompatibilityMapper.mapForImport(raw, snapshot)

        assertEquals(1, plan.schemaVersion)
        assertTrue(plan.needsLegacyPlaceholderTrain)
        assertEquals(3, plan.summary.importedSpottings)
        assertEquals(0, plan.summary.importedBingos)
        assertEquals(0, plan.summary.restoredCustomCovers)

        val ice = plan.spottingsToImport[0].record
        assertEquals("30000000-0000-0000-0000-00000000000a", ice.id)
        assertEquals("ice_3neo", ice.trainCatalogId)
        assertFalse(ice.isPendingIdentification)
        assertNull(ice.photoFileName)
        assertEquals(Instant.parse("2026-06-01T08:00:00.123Z").toEpochMilli(), ice.spottedAtEpochMs)

        val legacy = plan.spottingsToImport[1].record
        assertEquals(snapshot.legacy423430CatalogId, legacy.trainCatalogId)
        assertFalse(legacy.isPendingIdentification)

        val orphan = plan.spottingsToImport[2].record
        assertNull(orphan.trainCatalogId)
        assertTrue(orphan.isLegacyUnlinked)

        val points = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = plan.spottingsToImport.map { it.record },
            rarityByCatalogId = snapshot.trains.associate { it.catalogId to it.rarity } +
                (snapshot.legacy423430CatalogId to de.amon.trainsammler.domain.model.RarityTier.COMMON),
            rules = rules,
        )
        assertEquals(1275, points.values.sum())
    }

    @Test
    fun v2Backup_decodesPhotosDeduplicatesCaseInsensitivelyAndIgnoresDanglingLegacyCover() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val photoBase64 = Base64.getEncoder().encodeToString(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x01))
        val raw = """
            {
              "schemaVersion": 2,
              "exportedAt": "2026-06-15T12:00:00Z",
              "appVersion": "2.1",
              "spottings": [
                {
                  "id": "40000000-0000-0000-0000-00000000010A",
                  "spottedAt": "2026-06-15T08:00:00Z",
                  "trainCatalogID": "ice_3neo",
                  "photoBase64": "$photoBase64",
                  "isPendingIdentification": false
                },
                {
                  "id": "40000000-0000-0000-0000-00000000010a",
                  "spottedAt": "2026-06-15T08:05:00Z",
                  "trainCatalogID": "ice_3neo"
                },
                {
                  "id": "40000000-0000-0000-0000-000000000102",
                  "spottedAt": "2026-06-15T09:00:00Z",
                  "latitude": 91.0,
                  "longitude": 10.0
                }
              ],
              "customCovers": [
                {
                  "trainCatalogID": "ice_3neo",
                  "trainSeriesCode": "BR 408",
                  "spottingID": "40000000-0000-0000-0000-00000000010A"
                },
                {
                  "trainCatalogID": "legacy_s_bahn_423_430",
                  "trainSeriesCode": "BR 423 / 430",
                  "spottingID": "40000000-0000-0000-0000-000000000999"
                }
              ],
              "bingoGames": []
            }
        """.trimIndent()

        val plan = BackupCompatibilityMapper.mapForImport(raw, snapshot)

        assertFalse(plan.needsLegacyPlaceholderTrain)
        assertEquals(2, plan.summary.importedSpottings)
        assertEquals(1, plan.skippedDuplicateSpottingCount)
        assertEquals(1, plan.summary.restoredCustomCovers)
        assertEquals(1, plan.ignoredCustomCoverCount)
        assertNotNull(plan.spottingsToImport[0].photoBytes)
        assertEquals("40000000-0000-0000-0000-00000000010a.jpg", plan.spottingsToImport[0].record.photoFileName)
        assertTrue(plan.spottingsToImport[1].record.isUnidentified)
        assertNull(plan.spottingsToImport[1].record.latitude)
        assertNull(plan.spottingsToImport[1].record.longitude)

        // Reimport against already persisted records produces 0 new imports
        val reimport = BackupCompatibilityMapper.mapForImport(
            rawJson = raw,
            catalogSnapshot = snapshot,
            existingSpottings = plan.spottingsToImport.map {
                ExistingSpottingRef(
                    id = it.record.id.uppercase(),
                    trainCatalogId = it.record.trainCatalogId,
                    hasPhoto = it.record.hasPhoto,
                )
            },
            existingCustomCoverByTrainId = mapOf("ice_3neo" to "40000000-0000-0000-0000-00000000010a"),
        )
        assertEquals(0, reimport.summary.importedSpottings)
        assertEquals(0, reimport.summary.restoredCustomCovers)
        assertEquals(3, reimport.skippedDuplicateSpottingCount)
    }

    @Test(expected = BackupCompatibilityError.InvalidBase64Photo::class)
    fun corruptBase64_throwsCleanError() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val raw = """
            {
              "schemaVersion": 2,
              "exportedAt": "2026-06-01T10:00:00Z",
              "appVersion": "2.1",
              "bingoGames": [],
              "spottings": [
                {
                  "id": "50000000-0000-0000-0000-000000000002",
                  "spottedAt": "2026-06-01T09:00:00Z",
                  "trainCatalogID": "ice_3neo",
                  "photoBase64": "%%%NOT_VALID_BASE64%%%"
                }
              ]
            }
        """.trimIndent()
        BackupCompatibilityMapper.mapForImport(raw, snapshot)
    }

    @Test
    fun nonFiniteCoordinates_areSanitizedToNull() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val dto = TrainSammlerBackupDto(
            schemaVersion = 2,
            exportedAt = "2026-06-01T10:00:00Z",
            appVersion = "2.1",
            spottings = listOf(
                SpottingBackupDto(
                    id = "70000000-0000-0000-0000-000000000001",
                    spottedAt = "2026-06-01T10:00:00Z",
                    latitude = Double.NaN,
                    longitude = 8.6,
                ),
                SpottingBackupDto(
                    id = "70000000-0000-0000-0000-000000000002",
                    spottedAt = "2026-06-01T10:00:00Z",
                    latitude = 50.1,
                    longitude = Double.POSITIVE_INFINITY,
                ),
                SpottingBackupDto(
                    id = "70000000-0000-0000-0000-000000000003",
                    spottedAt = "2026-06-01T10:00:00Z",
                    latitude = 50.1,
                    longitude = null,
                ),
            ),
            bingoGames = emptyList(),
        )
        val plan = BackupCompatibilityMapper.mapForImport(dto, snapshot)
        plan.spottingsToImport.forEach {
            assertNull(it.record.latitude)
            assertNull(it.record.longitude)
        }
    }

    @Test(expected = BackupCompatibilityError.UnsupportedSchemaVersion::class)
    fun unsupportedSchemaVersion_throws() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val dto = TrainSammlerBackupDto(
            schemaVersion = 3,
            exportedAt = "2026-06-01T10:00:00Z",
            appVersion = "3.0",
            spottings = emptyList(),
            bingoGames = emptyList(),
        )
        BackupCompatibilityMapper.mapForImport(dto, snapshot)
    }

    @Test(expected = BackupCompatibilityError.InvalidBingoGrid::class)
    fun invalidBingoGrid_throws() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val dto = TrainSammlerBackupDto(
            schemaVersion = 2,
            exportedAt = "2026-06-01T10:00:00Z",
            appVersion = "2.1",
            spottings = emptyList(),
            bingoGames = listOf(
                BingoGameBackupDto(
                    id = "80000000-0000-0000-0000-000000000001",
                    startedAt = "2026-06-01T10:00:00Z",
                    gridSize = 3,
                    isBingoAchieved = false,
                    cells = listOf(
                        BingoCellBackupDto(
                            id = "81000000-0000-0000-0000-000000000001",
                            text = "Test",
                            iconName = "tram",
                            rarityRaw = "common",
                            isChecked = false,
                            isJoker = false,
                            positionIndex = 0,
                            likelihoodPercent = 50,
                            category = "Test",
                        ),
                    ),
                ),
            ),
        )
        BackupCompatibilityMapper.mapForImport(dto, snapshot)
    }

    @Test
    fun v2Backup_restoresValidLegacyCustomCoverWhenLegacySpottingExists() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val photoBase64 = Base64.getEncoder().encodeToString(
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x42),
        )
        val raw = """
            {
              "schemaVersion": 2,
              "exportedAt": "2026-06-15T12:00:00Z",
              "appVersion": "2.1",
              "spottings": [
                {
                  "id": "90000000-0000-0000-0000-000000000001",
                  "spottedAt": "2026-06-15T08:00:00Z",
                  "trainCatalogID": "legacy_s_bahn_423_430",
                  "trainSeriesCode": "BR 423 / 430",
                  "photoBase64": "$photoBase64",
                  "isPendingIdentification": false
                }
              ],
              "customCovers": [
                {
                  "trainCatalogID": "legacy_s_bahn_423_430",
                  "trainSeriesCode": "BR 423 / 430",
                  "spottingID": "90000000-0000-0000-0000-000000000001"
                }
              ],
              "bingoGames": []
            }
        """.trimIndent()

        val plan = BackupCompatibilityMapper.mapForImport(raw, snapshot)
        assertTrue(plan.needsLegacyPlaceholderTrain)
        assertEquals(1, plan.summary.importedSpottings)
        assertEquals(1, plan.summary.restoredCustomCovers)
        assertEquals(0, plan.ignoredCustomCoverCount)
        assertEquals("legacy_s_bahn_423_430", plan.customCoversToRestore.single().trainCatalogId)
        assertEquals("90000000-0000-0000-0000-000000000001", plan.customCoversToRestore.single().spottingId)
    }

    @Test(expected = BackupCompatibilityError.InvalidBase64Photo::class)
    fun nonJpegBase64Payload_throwsInvalidBase64Photo() = runTest {
        val snapshot = loadSnapshot(testScheduler)
        val nonJpegBase64 = Base64.getEncoder().encodeToString("plain-text-not-jpeg".toByteArray())
        val raw = """
            {
              "schemaVersion": 2,
              "exportedAt": "2026-06-01T10:00:00Z",
              "appVersion": "2.1",
              "bingoGames": [],
              "spottings": [
                {
                  "id": "91000000-0000-0000-0000-000000000001",
                  "spottedAt": "2026-06-01T09:00:00Z",
                  "trainCatalogID": "ice_3neo",
                  "photoBase64": "$nonJpegBase64"
                }
              ]
            }
        """.trimIndent()
        BackupCompatibilityMapper.mapForImport(raw, snapshot)
    }
}
