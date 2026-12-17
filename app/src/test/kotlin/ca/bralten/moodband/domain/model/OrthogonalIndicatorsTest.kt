package ca.bralten.moodband.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrthogonalIndicatorsTest {
    @Test
    fun `catalog contains all 22 indicators across upward and downward polarities with 4 anchors each`() {
        assertEquals(22, OrthogonalIndicator.entries.size)
        assertEquals(11, OrthogonalIndicator.byPolarity(IndicatorPolarity.UPWARD).size)
        assertEquals(11, OrthogonalIndicator.byPolarity(IndicatorPolarity.DOWNWARD).size)

        assertEquals(3, OrthogonalIndicator.byCategory(IndicatorCategory.COGNITIVE_ACCELERATION_FOCUS).size)
        assertEquals(3, OrthogonalIndicator.byCategory(IndicatorCategory.EXPRESSIVE_SOCIAL_ACTIVATION).size)
        assertEquals(3, OrthogonalIndicator.byCategory(IndicatorCategory.BEHAVIORAL_IMPULSE_REWARD).size)
        assertEquals(2, OrthogonalIndicator.byCategory(IndicatorCategory.PHYSIOLOGICAL_SELF_PERCEPTION).size)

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
        assertEquals(
            OrthogonalIndicator.RACING_CROWDED_THOUGHTS,
            OrthogonalIndicator.fromKey("RACING_CROWDED_THOUGHTS"),
        )
        assertNull(OrthogonalIndicator.fromKey("UNKNOWN_KEY"))
    }

    @Test
    fun `formatDaySummary excludes zero scores, filters by polarity, and preserves canonical order`() {
        val scores = mapOf(
            OrthogonalIndicator.SPIRALING_RUMINATION to 2,
            OrthogonalIndicator.ANXIETY to 0,
            OrthogonalIndicator.IMPULSIVITY to 2,
            OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 3,
            OrthogonalIndicator.TRAPPED_PANICKED to 2,
            OrthogonalIndicator.PHYSICAL_FATIGUE to 0,
        )
        assertEquals(
            "Racing Thoughts: 3, Impulsivity: 2, Trapped/Urge: 2, Spiraling: 2",
            OrthogonalIndicator.formatDaySummary(scores),
        )
        assertEquals(
            "Racing Thoughts: 3, Impulsivity: 2",
            OrthogonalIndicator.formatDaySummary(scores, IndicatorPolarity.UPWARD),
        )
        assertEquals(
            "Trapped/Urge: 2, Spiraling: 2",
            OrthogonalIndicator.formatDaySummary(scores, IndicatorPolarity.DOWNWARD),
        )
        assertEquals("", OrthogonalIndicator.formatDaySummary(mapOf(OrthogonalIndicator.ANXIETY to 0)))
    }

    @Test
    fun `isMixedStateDay requires moderate or severe scores on both polarities`() {
        assertFalse(
            OrthogonalIndicator.isMixedStateDay(
                mapOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 3,
                    OrthogonalIndicator.ANXIETY to 1,
                ),
            ),
        )
        assertFalse(
            OrthogonalIndicator.isMixedStateDay(
                mapOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 3,
                ),
            ),
        )
        assertTrue(
            OrthogonalIndicator.isMixedStateDay(
                mapOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 2,
                    OrthogonalIndicator.IMPULSIVITY to 2,
                    OrthogonalIndicator.TRAPPED_PANICKED to 3,
                ),
            ),
        )
    }

    @Test
    fun `ordered sorts subset according to canonical catalog order`() {
        val subset = setOf(
            OrthogonalIndicator.PHYSICAL_FATIGUE,
            OrthogonalIndicator.TRAPPED_PANICKED,
            OrthogonalIndicator.ANXIETY,
            OrthogonalIndicator.HYPERFOCUS_TUNNEL_VISION,
        )
        assertEquals(
            listOf(
                OrthogonalIndicator.HYPERFOCUS_TUNNEL_VISION,
                OrthogonalIndicator.TRAPPED_PANICKED,
                OrthogonalIndicator.ANXIETY,
                OrthogonalIndicator.PHYSICAL_FATIGUE,
            ),
            OrthogonalIndicator.ordered(subset),
        )
    }
}
