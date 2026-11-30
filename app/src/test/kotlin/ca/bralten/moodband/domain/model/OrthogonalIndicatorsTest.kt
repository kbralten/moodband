package ca.bralten.moodband.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrthogonalIndicatorsTest {
    @Test
    fun `catalog contains all 11 indicators across 3 categories with 4 anchors each`() {
        assertEquals(11, OrthogonalIndicator.entries.size)
        assertEquals(4, OrthogonalIndicator.byCategory(IndicatorCategory.ACUTE_DISTRESS_SAFETY).size)
        assertEquals(4, OrthogonalIndicator.byCategory(IndicatorCategory.HIGH_AROUSAL_COGNITIVE_FRICTION).size)
        assertEquals(3, OrthogonalIndicator.byCategory(IndicatorCategory.COGNITIVE_SOMATIC_BASELINE).size)

        for (indicator in OrthogonalIndicator.entries) {
            assertEquals(4, indicator.scaleAnchors.size)
            assertTrue(indicator.displayName.isNotBlank())
            assertTrue(indicator.shortLabel.isNotBlank())
            assertTrue(indicator.definition.isNotBlank())
        }
    }

    @Test
    fun `fromKey resolves valid keys and returns null for unknown keys`() {
        assertEquals(
            OrthogonalIndicator.TRAPPED_PANICKED,
            OrthogonalIndicator.fromKey("TRAPPED_PANICKED"),
        )
        assertNull(OrthogonalIndicator.fromKey("UNKNOWN_KEY"))
    }

    @Test
    fun `formatDaySummary excludes zero scores and preserves canonical catalog order`() {
        val scores = mapOf(
            OrthogonalIndicator.SPIRALING_RUMINATION to 2,
            OrthogonalIndicator.ANXIETY to 0,
            OrthogonalIndicator.TRAPPED_PANICKED to 2,
            OrthogonalIndicator.PHYSICAL_FATIGUE to 0,
        )
        assertEquals("Trapped/Urge: 2, Spiraling: 2", OrthogonalIndicator.formatDaySummary(scores))
        assertEquals("", OrthogonalIndicator.formatDaySummary(mapOf(OrthogonalIndicator.ANXIETY to 0)))
    }

    @Test
    fun `ordered sorts subset according to canonical catalog order`() {
        val subset = setOf(
            OrthogonalIndicator.PHYSICAL_FATIGUE,
            OrthogonalIndicator.TRAPPED_PANICKED,
            OrthogonalIndicator.ANXIETY,
        )
        assertEquals(
            listOf(
                OrthogonalIndicator.TRAPPED_PANICKED,
                OrthogonalIndicator.ANXIETY,
                OrthogonalIndicator.PHYSICAL_FATIGUE,
            ),
            OrthogonalIndicator.ordered(subset),
        )
    }
}
