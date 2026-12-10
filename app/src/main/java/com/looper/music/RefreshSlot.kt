package com.looper.music

import java.time.ZonedDateTime

/**
 * Which part of the day [t] is in, unique across days: morning from 06:00,
 * afternoon from 12:00, evening from 18:00 until 06:00 the next day.
 * Automatic refreshes run at most once per slot.
 */
fun refreshSlot(t: ZonedDateTime = ZonedDateTime.now()): Long {
    val overnight = t.hour < 6
    val day = t.toLocalDate().minusDays(if (overnight) 1L else 0L)
    val part = when {
        overnight || t.hour >= 18 -> 2
        t.hour < 12 -> 0
        else -> 1
    }
    return day.toEpochDay() * 3L + part
}
