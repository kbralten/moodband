package ca.bralten.moodband.data.health

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepIntervalMergerTest {
    @Test
    fun `merges overlapping intervals without double-counting`() {
        val t1 = Instant.parse("2026-11-26T00:00:00Z")
        val t2 = Instant.parse("2026-11-26T06:00:00Z") // 6h
        val t3 = Instant.parse("2026-11-26T02:00:00Z")
        val t4 = Instant.parse("2026-11-26T07:00:00Z") // extends to 7h
        val t5 = Instant.parse("2026-11-26T03:00:00Z")
        val t6 = Instant.parse("2026-11-26T04:00:00Z") // fully contained

        val seconds = HealthConnectSleepRepository.mergeSleepIntervalsSeconds(
            listOf(t3 to t4, t1 to t2, t5 to t6),
        )
        assertEquals(7L * 3600L, seconds)
    }

    @Test
    fun `sums disjoint intervals and ignores zero or negative spans`() {
        val nightStart = Instant.parse("2026-11-26T00:00:00Z")
        val nightEnd = Instant.parse("2026-11-26T06:00:00Z") // 6h
        val napStart = Instant.parse("2026-11-26T14:00:00Z")
        val napEnd = Instant.parse("2026-11-26T15:30:00Z") // 1.5h

        val seconds = HealthConnectSleepRepository.mergeSleepIntervalsSeconds(
            listOf(nightStart to nightEnd, napStart to napEnd, napEnd to napStart),
        )
        assertEquals((7 * 3600 + 1800).toLong(), seconds)
        assertEquals(0L, HealthConnectSleepRepository.mergeSleepIntervalsSeconds(emptyList()))
    }
}
