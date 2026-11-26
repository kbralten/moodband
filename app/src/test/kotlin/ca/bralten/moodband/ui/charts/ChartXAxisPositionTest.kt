package ca.bralten.moodband.ui.charts

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartXAxisPositionTest {
    @Test
    fun `positions reflect calendar gaps proportionally`() {
        val d1 = LocalDate.of(2026, 11, 1)
        val d2 = LocalDate.of(2026, 11, 2)
        val d3 = LocalDate.of(2026, 11, 11) // 10-day total span

        val xs = computeNormalizedXPositions(listOf(d1, d2, d3))
        assertEquals(3, xs.size)
        assertEquals(0.0f, xs[0], 0.001f)
        assertEquals(0.1f, xs[1], 0.001f)
        assertEquals(1.0f, xs[2], 0.001f)
    }

    @Test
    fun `single point centers at 0_5 and empty returns empty`() {
        assertEquals(emptyList<Float>(), computeNormalizedXPositions(emptyList()))
        assertEquals(listOf(0.5f), computeNormalizedXPositions(listOf(LocalDate.of(2026, 11, 1))))
    }
}
