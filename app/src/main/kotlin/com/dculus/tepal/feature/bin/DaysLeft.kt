package com.dculus.tepal.feature.bin

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Calendar days until Android removes an item: 0 on the last day. Counted by date where the person is, so it changes
 * at their midnight. Null when Android gives no time.
 */
fun daysLeft(expiresAtSeconds: Long?, nowMillis: Long, zone: ZoneId): Int? {
    if (expiresAtSeconds == null) return null
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val last = Instant.ofEpochSecond(expiresAtSeconds).atZone(zone).toLocalDate()
    return ChronoUnit.DAYS.between(today, last).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
}
