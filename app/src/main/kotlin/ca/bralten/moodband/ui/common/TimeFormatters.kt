package ca.bralten.moodband.ui.common

import android.content.Context
import android.text.format.DateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatLocalTime(context: Context, time: LocalTime): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

fun formatDurationCompact(minutes: Int): String {
    val clamped = minutes.coerceAtLeast(0)
    val h = clamped / 60
    val m = clamped % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

fun formatSleepStagesInline(
    deepMinutes: Int?,
    remMinutes: Int?,
    lightMinutes: Int?,
): String {
    val parts = buildList {
        if (deepMinutes != null) add("Deep ${formatDurationCompact(deepMinutes)}")
        if (remMinutes != null) add("REM ${formatDurationCompact(remMinutes)}")
        if (lightMinutes != null) add("Light ${formatDurationCompact(lightMinutes)}")
    }
    return parts.joinToString(" • ")
}
