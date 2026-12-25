package de.amon.trainsammler.domain

import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TzAndUuidNormalizerTest {
    @Test
    fun tzNormalizer_handlesPrefixesWhitespaceAndCase() {
        assertNull(TzNormalizer.normalize(null))
        assertNull(TzNormalizer.normalize(""))
        assertNull(TzNormalizer.normalize("   \t\n  "))
        assertNull(TzNormalizer.normalize("tz"))
        assertNull(TzNormalizer.normalize("TZ."))
        assertNull(TzNormalizer.normalize("  tz.   "))

        assertEquals("8012", TzNormalizer.normalize("tz 8012"))
        assertEquals("8012", TzNormalizer.normalize("  Tz  8012  "))
        assertEquals("9001", TzNormalizer.normalize("9001"))
        assertEquals("9002", TzNormalizer.normalize("TZ. 9002"))
        assertEquals("403 001", TzNormalizer.normalize("403 001"))
        assertEquals("9457A", TzNormalizer.normalize("tz. 9457a"))
        assertEquals("ICE-1", TzNormalizer.normalize("ice-1"))
        assertEquals("ABC", TzNormalizer.normalize("tzabc"))
        assertEquals("-42", TzNormalizer.normalize("tz-42"))
    }

    @Test
    fun tzNormalizer_normalizeOptionalText_trimsAndNullsEmpty() {
        assertNull(TzNormalizer.normalizeOptionalText(null))
        assertNull(TzNormalizer.normalizeOptionalText(""))
        assertNull(TzNormalizer.normalizeOptionalText("   "))
        assertEquals("Köln Hbf", TzNormalizer.normalizeOptionalText("  Köln Hbf  "))
    }

    @Test
    fun uuidNormalizer_normalizesToLowercaseAndComparesCaseInsensitively() {
        val upper = "00000000-0000-0000-0000-00000000000F"
        val lower = "00000000-0000-0000-0000-00000000000a"

        assertEquals("00000000-0000-0000-0000-00000000000f", UuidNormalizer.normalize("  $upper  "))
        assertEquals(lower, UuidNormalizer.normalize(lower))
        assertTrue(
            "Mixed-case comparison must put ...000a before ...000F (not ASCII 'F' < 'a')",
            UuidNormalizer.compareCaseInsensitive(lower, upper) < 0,
        )
        assertTrue(UuidNormalizer.compareCaseInsensitive(upper, lower) > 0)
        assertEquals(0, UuidNormalizer.compareCaseInsensitive(upper, upper.lowercase()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun uuidNormalizer_rejectsInvalidUuid() {
        UuidNormalizer.normalize("not-a-uuid")
    }

    @Test
    fun uuidNormalizer_normalizeOrNull_returnsNullForInvalid() {
        assertNull(UuidNormalizer.normalizeOrNull(null))
        assertNull(UuidNormalizer.normalizeOrNull("   "))
        assertNull(UuidNormalizer.normalizeOrNull("invalid"))
        assertEquals(
            "20000000-0000-0000-0000-00000000000f",
            UuidNormalizer.normalizeOrNull("20000000-0000-0000-0000-00000000000F"),
        )
    }
}
