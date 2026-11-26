package ca.bralten.moodband.domain.mood

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieveDunnerScaleTest {
    @Test
    fun `scale defines all 11 milestone anchors from 100 down to 0`() {
        assertEquals(11, FieveDunnerScale.anchors.size)
        assertEquals((100 downTo 0 step 10).toList(), FieveDunnerScale.anchors.map { it.score })
    }

    @Test
    fun `edge anchors clamp offsets properly at 100 and 0`() {
        assertEquals(-5..0, FieveDunnerScale.allowedOffsetsForAnchor(100))
        assertEquals(0..5, FieveDunnerScale.allowedOffsetsForAnchor(0))
        assertEquals(-5..5, FieveDunnerScale.allowedOffsetsForAnchor(60))

        assertEquals(100, FieveDunnerScale.computeScore(100, 4))
        assertEquals(0, FieveDunnerScale.computeScore(0, -3))
        assertEquals(63, FieveDunnerScale.computeScore(60, 3))
        assertEquals(47, FieveDunnerScale.computeScore(50, -3))
    }

    @Test
    fun `directional transient validation enforces strict inequality against baseline`() {
        assertFalse(FieveDunnerScale.isValidTransientHigh(baseline = 60, candidate = 60))
        assertFalse(FieveDunnerScale.isValidTransientHigh(baseline = 60, candidate = 59))
        assertTrue(FieveDunnerScale.isValidTransientHigh(baseline = 60, candidate = 61))
        assertTrue(FieveDunnerScale.isValidTransientHigh(baseline = 60, candidate = 100))

        assertFalse(FieveDunnerScale.isValidTransientLow(baseline = 60, candidate = 60))
        assertFalse(FieveDunnerScale.isValidTransientLow(baseline = 60, candidate = 61))
        assertTrue(FieveDunnerScale.isValidTransientLow(baseline = 60, candidate = 59))
        assertTrue(FieveDunnerScale.isValidTransientLow(baseline = 60, candidate = 0))
    }

    @Test
    fun `reconcileTransients drops invalid transients when baseline moves`() {
        val (hi1, lo1) = FieveDunnerScale.reconcileTransients(
            baseline = 75,
            transientHigh = 75,
            transientLow = 50,
        )
        assertNull(hi1)
        assertEquals(50, lo1)

        val (hi2, lo2) = FieveDunnerScale.reconcileTransients(
            baseline = 40,
            transientHigh = 75,
            transientLow = 50,
        )
        assertEquals(75, hi2)
        assertNull(lo2)
    }
}
