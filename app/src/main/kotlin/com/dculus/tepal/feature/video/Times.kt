package com.dculus.tepal.feature.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import java.util.Locale

/** 1:05.3, or 1:02:05.3 from an hour. Tenths, because a trim is finer than seconds. */
internal fun clock(millis: Long, locale: Locale = Locale.getDefault()): String {
    val tenths = (millis + 50) / 100
    val seconds = tenths / 10
    val rest = String.format(locale, "%02d.%d", seconds % 60, tenths % 10)
    val minutes = seconds / 60
    return if (minutes < 60) {
        String.format(locale, "%d:%s", minutes, rest)
    } else {
        String.format(locale, "%d:%02d:%s", minutes / 60, minutes % 60, rest)
    }
}

/** The same time in words, for TalkBack. */
@Composable
internal fun spokenTime(millis: Long): String {
    val seconds = millis / 1_000
    val minutes = (seconds / 60).toInt()
    val rest = (seconds % 60).toInt()
    val spokenSeconds = pluralStringResource(R.plurals.video_seconds, rest, rest)
    if (minutes == 0) return spokenSeconds
    return stringResource(
        R.string.video_minutes_seconds,
        pluralStringResource(R.plurals.video_minutes, minutes, minutes),
        spokenSeconds,
    )
}
