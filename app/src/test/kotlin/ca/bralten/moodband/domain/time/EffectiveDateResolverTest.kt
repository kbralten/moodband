package ca.bralten.moodband.domain.time

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectiveDateResolverTest {
    private val zone = ZoneId.of("America/Toronto")
    private val defaultCutoff = LocalTime.of(6, 0)

    @Test
    fun `early morning before cutoff attributes to yesterday`() {
        val now = ZonedDateTime.of(2026, 11, 26, 1, 30, 0, 0, zone)
        assertEquals(LocalDate.of(2026, 11, 25), EffectiveDateResolver.effectiveLogDate(now, defaultCutoff))
        assertTrue(EffectiveDateResolver.isBeforeOvernightCutoff(now, defaultCutoff))
    }

    @Test
    fun `one minute before cutoff still attributes to yesterday`() {
        val now = ZonedDateTime.of(2026, 11, 26, 5, 59, 0, 0, zone)
        assertEquals(LocalDate.of(2026, 11, 25), EffectiveDateResolver.effectiveLogDate(now, defaultCutoff))
        assertTrue(EffectiveDateResolver.isBeforeOvernightCutoff(now, defaultCutoff))
    }

    @Test
    fun `exact cutoff time attributes to today`() {
        val now = ZonedDateTime.of(2026, 11, 26, 6, 0, 0, 0, zone)
        assertEquals(LocalDate.of(2026, 11, 26), EffectiveDateResolver.effectiveLogDate(now, defaultCutoff))
        assertFalse(EffectiveDateResolver.isBeforeOvernightCutoff(now, defaultCutoff))
    }

    @Test
    fun `custom cutoff and midnight crossing work accurately`() {
        val customCutoff = LocalTime.of(3, 30)
        val afterMidnight = ZonedDateTime.of(2026, 12, 1, 0, 5, 0, 0, zone)
        assertEquals(LocalDate.of(2026, 11, 30), EffectiveDateResolver.effectiveLogDate(afterMidnight, customCutoff))

        val afterCustomCutoff = ZonedDateTime.of(2026, 12, 1, 4, 0, 0, 0, zone)
        assertEquals(LocalDate.of(2026, 12, 1), EffectiveDateResolver.effectiveLogDate(afterCustomCutoff, customCutoff))
    }

    @Test
    fun `sleep uses forward attribution to wake-up date`() {
        val wakeAt5Am = ZonedDateTime.of(2026, 11, 26, 5, 0, 0, 0, zone)
        assertEquals(LocalDate.of(2026, 11, 26), EffectiveDateResolver.sleepWakeUpDate(wakeAt5Am))
    }
}
