package com.dculus.tepal.core.search

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/** What an item is, as bits. */
internal object Kind {
    const val PHOTO = 1
    const val VIDEO = 2
    const val SCREENSHOT = 4
    const val FAVOURITE = 8
    const val GIF = 16
}

/** What a date or type word asks for. */
internal sealed interface Filter {
    /** Null parts match anything. [months] are 1 to 12. */
    data class OnDate(val months: Set<Int>? = null, val day: Int? = null) : Filter

    /** A year, or the start of one still being typed. */
    data class InYear(val prefix: String) : Filter

    data class OnWeekday(val days: Set<DayOfWeek>) : Filter

    /** Both ends included, as days since 1970. */
    data class Between(val first: Long, val last: Long) : Filter

    data class OfKind(val bits: Int) : Filter
}

/**
 * One thing an item must match: [filter], or else every one of [words] in its names, so that a file called
 * "December" is still found by that word.
 */
internal data class Clause(val words: List<String>, val filter: Filter? = null)

/** Turns typed words into clauses. Month and weekday names are [locale]'s and English. */
internal class QueryParser(private val locale: Locale) {
    private val months: List<Pair<List<String>, Int>> =
        names(listOf("MMMM", "LLLL", "MMM", "LLL"), Month.entries.map { LocalDate.of(2001, it, 1) }) { it.monthValue }

    // 1 January 2001 was a Monday.
    private val weekdays: List<Pair<List<String>, DayOfWeek>> =
        names(listOf("EEEE", "cccc", "EEE", "ccc"), (1..7).map { LocalDate.of(2001, 1, it) }) { it.dayOfWeek }

    private fun <T> names(
        patterns: List<String>,
        dates: List<LocalDate>,
        value: (LocalDate) -> T,
    ): List<Pair<List<String>, T>> = listOf(locale, Locale.ENGLISH).distinct().flatMap { language ->
        patterns.flatMap { pattern ->
            val format = DateTimeFormatter.ofPattern(pattern, language)
            dates.map { wordsOf(format.format(it)) to value(it) }
        }
    }
        // Some languages have only a number for a short month name, which would swallow every number.
        .filter { (words, _) -> words.isNotEmpty() && !words.all { word -> word.all(Char::isDigit) } }
        .distinct()

    fun parse(words: List<String>, today: LocalDate): List<Clause> {
        val clauses = ArrayList<Clause>(words.size)
        var i = 0
        while (i < words.size) {
            val (clause, used) = dayThenMonth(words, i)
                ?: month(words, i)
                ?: last(words, i, today)
                ?: (Clause(listOf(words[i]), single(words[i], today)) to 1)
            clauses += clause
            i += used
        }
        return clauses
    }

    private fun dayThenMonth(words: List<String>, at: Int): Pair<Clause, Int>? {
        val day = day(words[at]) ?: return null
        val (found, length) = named(months, words, at + 1) ?: return null
        return Clause(words.subList(at, at + 1 + length), Filter.OnDate(found, day)) to 1 + length
    }

    private fun month(words: List<String>, at: Int): Pair<Clause, Int>? {
        val (found, length) = named(months, words, at) ?: return null
        val day = words.getOrNull(at + length)?.let(::day)
        val used = if (day == null) length else length + 1
        return Clause(words.subList(at, at + used), Filter.OnDate(found, day)) to used
    }

    private fun last(words: List<String>, at: Int, today: LocalDate): Pair<Clause, Int>? {
        if (words[at] != "last") return null
        val next = words.getOrNull(at + 1) ?: return null
        val (first, end) = when {
            "week".startsWith(next) -> {
                val start = today.with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))
                start.minusWeeks(1) to start.minusDays(1)
            }
            "month".startsWith(next) -> {
                val start = today.withDayOfMonth(1)
                start.minusMonths(1) to start.minusDays(1)
            }
            "year".startsWith(next) -> {
                val start = today.withDayOfYear(1)
                start.minusYears(1) to start.minusDays(1)
            }
            else -> return null
        }
        return Clause(words.subList(at, at + 2), Filter.Between(first.toEpochDay(), end.toEpochDay())) to 2
    }

    private fun single(word: String, today: LocalDate): Filter? {
        if (word.length in 3..4 && word.all(Char::isDigit) && (word.startsWith("19") || word.startsWith("20"))) {
            return Filter.InYear(word)
        }
        if (starts("today", word)) return today.toEpochDay().let { Filter.Between(it, it) }
        if (starts("yesterday", word)) return (today.toEpochDay() - 1).let { Filter.Between(it, it) }
        val days = weekdays.filter { (name, _) -> name.size == 1 && starts(name[0], word) }
        if (days.isNotEmpty()) return Filter.OnWeekday(days.mapTo(HashSet()) { it.second })
        val bits = kinds.filter { starts(it.first, word) }.fold(0) { all, kind -> all or kind.second }
        return if (bits != 0) Filter.OfKind(bits) else null
    }

    /** The values whose name begins at [at], and how many words the longest such name took. */
    private fun <T> named(names: List<Pair<List<String>, T>>, words: List<String>, at: Int): Pair<Set<T>, Int>? {
        var length = 0
        val found = HashSet<T>()
        for ((name, value) in names) {
            if (at + name.size > words.size || name.size < length) continue
            val whole = (0 until name.lastIndex).all { words[at + it] == name[it] }
            if (!whole || !starts(name.last(), words[at + name.lastIndex], name.size > 1)) continue
            if (name.size > length) found.clear()
            length = name.size
            found += value
        }
        return if (found.isEmpty()) null else found to length
    }

    /** [word] is [name], or enough of its beginning to mean it. */
    private fun starts(name: String, word: String, afterOtherWords: Boolean = false): Boolean =
        word == name || (word.length >= MIN_PREFIX || afterOtherWords) && name.startsWith(word)

    private fun day(word: String): Int? {
        val digits = if (word.length > 2 && word.takeLast(2) in ordinals) word.dropLast(2) else word
        if (digits.length > 2 || !digits.all(Char::isDigit)) return null
        return digits.toIntOrNull()?.takeIf { it in 1..31 }
    }

    private companion object {
        const val MIN_PREFIX = 3
        val ordinals = setOf("st", "nd", "rd", "th")
        val kinds = listOf(
            "photos" to Kind.PHOTO,
            "videos" to Kind.VIDEO,
            "screenshots" to Kind.SCREENSHOT,
            "favourites" to Kind.FAVOURITE,
            "favorites" to Kind.FAVOURITE,
            "gifs" to Kind.GIF,
        )
    }
}
