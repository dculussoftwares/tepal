package com.dculus.tepal.feature.viewer

import android.content.Context
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** "Monday, 28 December", with the year only when it isn't this one, in the person's language. */
fun dayTitle(millis: Long, locale: Locale, nowMillis: Long = System.currentTimeMillis()): String {
    fun year(at: Long) = Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.YEAR)
    val skeleton = if (year(millis) == year(nowMillis)) "EEEEdMMMM" else "EEEEdMMMMyyyy"
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(millis))
}

/** Follows the phone's 12 or 24 hour setting. */
fun timeOfDay(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

/** "0:09", "12:05", "1:02:03". */
fun formatDuration(millis: Long, locale: Locale = Locale.getDefault()): String {
    val total = millis.coerceAtLeast(0) / 1000
    val hours = total / 3600
    val minutes = total / 60 % 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(locale, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(locale, "%d:%02d", minutes, seconds)
    }
}
