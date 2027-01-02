package com.dculus.tepal.feature.swipe

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.DateLabels
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun rememberLabels(): DateLabels {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { DateLabels(locale) }
}

internal fun DateLabels.dateOf(item: MediaItem): String =
    date(Instant.ofEpochMilli(item.takenAtMillis).atZone(ZoneId.systemDefault()).toLocalDate())

/** "May 2026", "WhatsApp" or "Screenshots". */
@Composable
internal fun pileName(key: PileKey): String = when (key) {
    is PileKey.Month -> rememberLabels().month(key.month)
    PileKey.WhatsApp -> stringResource(R.string.swipe_whatsapp)
    PileKey.Screenshots -> stringResource(R.string.swipe_screenshots)
}

/** "May", or "May 2025" for another year. */
@Composable
internal fun shortPileName(key: PileKey): String =
    if (key is PileKey.Month) rememberLabels().monthOfDay(key.month.atDay(1)) else pileName(key)

@Composable
internal fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)
