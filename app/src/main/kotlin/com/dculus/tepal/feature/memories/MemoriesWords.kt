package com.dculus.tepal.feature.memories

import android.content.res.Resources
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.memories.Memory
import com.dculus.tepal.core.memories.dateIn
import com.dculus.tepal.core.ui.DateLabels
import java.time.ZoneId
import java.util.Locale

internal fun MediaItem.dateWords(locale: Locale): String =
    DateLabels(locale).date(dateIn(ZoneId.systemDefault()))

internal fun Resources.yearsAgo(years: Int): String = getQuantityString(R.plurals.memories_years_ago, years, years)

/** The second line under "3 years ago": the place, else only the date. */
internal fun Memory.placeOrDate(locale: Locale): String = place ?: cover.dateWords(locale)

internal fun titleOf(week: Boolean): Int = if (week) R.string.memories_week else R.string.memories_title
