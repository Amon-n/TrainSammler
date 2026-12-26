package de.amon.trainsammler.domain

import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.RarityPointsDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.generatedSharedAssetsDir
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpottingXpCalculatorTest {
    private val rules: GamificationRulesDto by lazy {
        SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
            .loadGamificationRules()
    }

    private fun epoch(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun firstCatchRareWithNewTz_earnsDoubleBasePlusTzBonus() {
        val reward = SpottingXpCalculator.calculateRewardForCandidate(
            rarity = RarityTier.RARE,
            tzNumber = "tz 8012",
            existingSpottingsForTrain = emptyList(),
            rules = rules,
        )
        assertTrue(reward.isFirstCatch)
        assertTrue(reward.isNewTzUnit)
        assertEquals(1025, reward.earnedPoints)
    }

    @Test
    fun repeatCatchAndNormalizedTzDuplicates_calculatedDeterministically() {
        val s1 = SpottingRecord(
            id = "20000000-0000-0000-0000-000000000101",
            trainCatalogId = "ice_4",
            spottedAtEpochMs = epoch("2026-06-01T10:00:00Z"),
            tzNumber = "tz 9001",
        )
        val s2 = SpottingRecord(
            id = "20000000-0000-0000-0000-000000000102",
            trainCatalogId = "ice_4",
            spottedAtEpochMs = epoch("2026-06-01T10:01:00Z"),
            tzNumber = "9001",
        )
        val s3 = SpottingRecord(
            id = "20000000-0000-0000-0000-000000000103",
            trainCatalogId = "ice_4",
            spottedAtEpochMs = epoch("2026-06-01T10:02:00Z"),
            tzNumber = "TZ. 9002",
        )

        val points = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = listOf(s3, s1, s2),
            rarityByCatalogId = mapOf("ice_4" to RarityTier.COMMON),
            rules = rules,
        )

        assertEquals(225, points[s1.id])
        assertEquals(100, points[s2.id])
        assertEquals(125, points[s3.id])
        assertEquals(450, points.values.sum())
    }

    @Test
    fun sameTimestampTiebreak_usesCaseInsensitiveUuidOrder() {
        val upper = SpottingRecord(
            id = "00000000-0000-0000-0000-00000000000F",
            trainCatalogId = "ice_3neo",
            spottedAtEpochMs = epoch("2026-06-01T12:00:00Z"),
            tzNumber = "Tz 8002",
        )
        val lower = SpottingRecord(
            id = "00000000-0000-0000-0000-00000000000a",
            trainCatalogId = "ice_3neo",
            spottedAtEpochMs = epoch("2026-06-01T12:00:00Z"),
            tzNumber = "Tz 8001",
        )

        val points = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = listOf(upper, lower),
            rarityByCatalogId = mapOf("ice_3neo" to RarityTier.RARE),
            rules = rules,
        )

        assertEquals(1025, points["00000000-0000-0000-0000-00000000000a"])
        assertEquals(525, points["00000000-0000-0000-0000-00000000000f"])
    }

    @Test
    fun unidentifiedAndLegacyOrphanSpottings_awardExactRulePoints() {
        val unidentified = SpottingRecord(
            id = "20000000-0000-0000-0000-000000000301",
            trainCatalogId = null,
            spottedAtEpochMs = epoch("2026-06-02T14:30:00Z"),
            isPendingIdentification = true,
        )
        val legacyOrphan = SpottingRecord(
            id = "20000000-0000-0000-0000-000000000601",
            trainCatalogId = null,
            spottedAtEpochMs = epoch("2026-01-15T12:00:00Z"),
            isPendingIdentification = false,
        )

        val points = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = listOf(unidentified, legacyOrphan),
            rarityByCatalogId = emptyMap(),
            rules = rules,
        )

        assertEquals(0, points[unidentified.id])
        assertEquals(50, points[legacyOrphan.id])
    }

    @Test
    fun calculateRewardForCandidate_excludesSelfIdForIdentification() {
        val spot = SpottingRecord(
            id = "20000000-0000-0000-0000-000000000401",
            trainCatalogId = "ice_3neo",
            spottedAtEpochMs = epoch("2026-06-02T14:30:00Z"),
            tzNumber = "Tz 8012",
        )
        val reward = SpottingXpCalculator.calculateRewardForCandidate(
            rarity = RarityTier.RARE,
            tzNumber = "Tz 8012",
            existingSpottingsForTrain = listOf(spot),
            rules = rules,
            excludingSpottingId = spot.id.uppercase(),
        )
        assertTrue(reward.isFirstCatch)
        assertTrue(reward.isNewTzUnit)
        assertEquals(1025, reward.earnedPoints)
    }

    @Test
    fun usesGamificationRulesDtoWithoutHardcodedConstants() {
        val customRules = rules.copy(
            spotting = rules.spotting.copy(
                firstCatchMultiplier = 3,
                uniqueTzBonusPoints = 40,
                pendingIdentificationPoints = 5,
                legacyUnlinkedFallbackPoints = 77,
                rarityPoints = RarityPointsDto(common = 10, uncommon = 20, rare = 30, legendary = 40),
            ),
        )
        val reward = SpottingXpCalculator.calculateRewardForCandidate(
            rarity = RarityTier.COMMON,
            tzNumber = "tz 1",
            existingSpottingsForTrain = emptyList(),
            rules = customRules,
        )
        assertEquals(70, reward.earnedPoints) // 10 * 3 + 40
        assertFalse(reward.earnedPoints == 225)

        val points = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = listOf(
                SpottingRecord("00000000-0000-0000-0000-000000000001", null, 1L, isPendingIdentification = true),
                SpottingRecord("00000000-0000-0000-0000-000000000002", null, 2L, isPendingIdentification = false),
            ),
            rarityByCatalogId = emptyMap(),
            rules = customRules,
        )
        assertEquals(5, points["00000000-0000-0000-0000-000000000001"])
        assertEquals(77, points["00000000-0000-0000-0000-000000000002"])
    }
}
