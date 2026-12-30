package com.dculus.tepal.feature.photos

import android.text.format.DateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Locale

/** Dates as people who use [locale] write them. */
class DateLabels(private val locale: Locale, private val thisYear: Int = LocalDate.now().year) {
    private fun pattern(pattern: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(pattern, locale).withDecimalStyle(DecimalStyle.of(locale))

    private fun skeleton(skeleton: String) = pattern(DateFormat.getBestDateTimePattern(locale, skeleton))

    private val dayNumber = pattern("d")
    private val weekday = pattern("cccc")
    private val monthOnly = skeleton("LLLL")
    private val monthAndYear = skeleton("LLLLy")
    private val full = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
        .withDecimalStyle(DecimalStyle.of(locale))

    fun dayNumber(date: LocalDate): String = dayNumber.format(date)

    fun weekday(date: LocalDate): String = weekday.format(date)

    /** Under the weekday: the month, with the year when it is not this one. */
    fun monthOfDay(date: LocalDate): String =
        (if (date.year == thisYear) monthOnly else monthAndYear).format(date)

    fun month(month: YearMonth): String = monthAndYear.format(month)

    fun year(year: Int): String = String.format(locale, "%d", year)

    fun date(date: LocalDate): String = full.format(date)

    /** `0:23`, or `1:02:03` for an hour or more. */
    fun length(millis: Long): String {
        val seconds = millis / 1000
        return if (seconds >= 3600) {
            String.format(locale, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        } else {
            String.format(locale, "%d:%02d", seconds / 60, seconds % 60)
        }
    }
}
