package com.dculus.tepal.feature.phototext

enum class FindKind { Total, Amount, Phone, Date, Email, Web }

/** Something people often want from a photo of a bill, a sign or a card. [text] is as it stands there. */
data class Find(val kind: FindKind, val text: String)

/**
 * Picks out what looks like a total, a phone number, a date and so on from [rows] of text. These are plain rules about
 * how such things are written, so they miss some and can take one number for another. The words on the screen stay the truth.
 */
fun findsIn(rows: List<String>): List<Find> {
    val found = LinkedHashSet<Find>()
    val amounts = LinkedHashSet<Find>()
    for (row in rows) {
        // What one rule has taken, the next ones do not see: a date must not turn into a phone number.
        var left = row
        fun take(pattern: Regex, kind: FindKind, fits: (MatchResult) -> Boolean = { true }) {
            for (match in pattern.findAll(left).filter(fits).toList()) {
                found += Find(kind, match.value.trim().trimEnd('.', ',', ';', ':'))
                left = left.replaceRange(match.range, " ".repeat(match.value.length))
            }
        }
        take(EMAIL, FindKind.Email)
        take(WEB, FindKind.Web)
        take(BARE_WEB, FindKind.Web)
        for (date in DATES) take(date, FindKind.Date, ::isDate)
        val total = TOTAL.containsMatchIn(row) && !NOT_THE_TOTAL.containsMatchIn(row)
        // On the line of the total the sign may be missing: the last number there is the amount.
        val amount = MONEY.findAll(left).lastOrNull() ?: if (total) PLAIN_AMOUNT.findAll(left).lastOrNull() else null
        if (total && amount != null) {
            amounts += Find(FindKind.Total, amount.value.trim())
        } else {
            MONEY.findAll(left).forEach { amounts += Find(FindKind.Amount, it.value.trim()) }
        }
        left = left.replace(MONEY) { " ".repeat(it.value.length) }
        val called = PHONE_WORD.containsMatchIn(row)
        val numbered = NUMBER_WORD.containsMatchIn(row)
        take(PHONE, FindKind.Phone) { isPhone(it.value, called, numbered) }
    }
    // With a total, the price of each thing on the bill is only in the way. The last total is the one after tax.
    val money = amounts.filter { it.kind == FindKind.Total }.takeLast(1)
        .ifEmpty { amounts.take(MOST_OF_A_KIND) }
    return (money + found).groupBy { it.kind }.toSortedMap().flatMap { it.value.take(MOST_OF_A_KIND) }
}

private const val MOST_OF_A_KIND = 3

private val ignoreCase = RegexOption.IGNORE_CASE

private val EMAIL = Regex("""[a-z0-9][a-z0-9._%+-]*@[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]{2,}""", ignoreCase)
private val WEB = Regex("""(https?://|www\.)[a-z0-9-]+(\.[a-z0-9-]+)+(:\d+)?(/[^\s"<>]*)?""", ignoreCase)

// Without www only the usual endings, and not in mixed case: "end.In" is two sentences.
private val BARE_WEB = Regex(
    """(?<![\w.@/-])[A-Za-z0-9][A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*""" +
        """\.(com|org|net|in|co\.uk|io|app|dev|COM|ORG|NET|IN|CO\.UK)(?![\w.-]*\w)(/[^\s"<>]*)?""",
)

private const val MONTH =
    "(jan(uary)?|feb(ruary)?|mar(ch)?|apr(il)?|may|june?|july?|aug(ust)?|sept?(ember)?|oct(ober)?|nov(ember)?|dec(ember)?)"
private val DATES = listOf(
    Regex("""(?<![\d.,/-])\d{4}([-/.])\d{1,2}\1\d{1,2}(?![\d/-])"""),
    Regex("""(?<![\d.,/-])\d{1,2}([-/.])\d{1,2}\1(\d{4}|\d{2})(?![\d/-]|[.,]\d)"""),
    Regex("""(?<![\w.])\d{1,2}(st|nd|rd|th)?[ -]?$MONTH\.?,?[ -]?'?(\d{4}|\d{2})?(?![\w'])""", ignoreCase),
    Regex("""(?<!\w)$MONTH\.? ?\d{1,2}(st|nd|rd|th)?(,? ?\d{4})?(?!\w)""", ignoreCase),
)

private fun isDate(match: MatchResult): Boolean {
    val numbers = Regex("""\d+""").findAll(match.value).map { it.value.toInt() }.toList()
    if (match.value.any(Char::isLetter)) return numbers.any { it in 1..31 }
    // Day first or month first, both are in use; but one of them must be a month.
    val (a, b) = if (numbers[0] > 31) numbers[1] to numbers[2] else numbers[0] to numbers[1]
    return a in 1..31 && b in 1..31 && (a <= 12 || b <= 12)
}

private const val NUMBER = """\d{1,3}(?:[,' ]\d{2,3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?"""
private val MONEY = Regex(
    """(?<!\w)(?:[₹$€£¥₫₩₺₽]|Rs\.?|INR|USD|EUR|GBP|US\$|R\$) ?-?(?:$NUMBER)(?:/-)?(?!\w)|""" +
        """(?<![\w.,])(?:$NUMBER) ?(?:€|kr\b|zł|Kč|USD|EUR|GBP|INR|/-)""",
    ignoreCase,
)
private val PLAIN_AMOUNT = Regex("""(?<![\w.,/-])(?:\d{1,3}(?:,\d{2,3})+|\d+)[.,]\d{2}(?![\w.,/])""")
private val TOTAL = Regex("""\btotal\b|amount (due|payable)|balance due|मात्रा|कुल|மொத்தம்|మొత్తం""", ignoreCase)
private val NOT_THE_TOTAL = Regex("""sub.?total|total (qty|items|quantity|savings|discount)""", ignoreCase)

private val PHONE = Regex("""(?<![\w.,/@#-])(\+ ?)?\(?\d(?:[ ()-]{0,2}\d){6,14}(?![\w@/]|[.,]\d)""")
private val PHONE_WORD = Regex(
    """\b(ph|phone|tel|telephone|mob|mobile|cell|call|ring|contact|whatsapp|fax|helpline)\b|फ़ोन|फोन|मोबाइल|தொலைபேசி|கைபேசி|ఫోన్""",
    ignoreCase,
)
private val NUMBER_WORD = Regex(
    """\b(no|number|id|ref|reference|a/c|account|order|invoice|bill|txn|upi|gstin?|vat|pan|card|aadhaar|pin|code)\b""",
    ignoreCase,
)

/** [called] is that the row speaks of a phone, [numbered] that it speaks of some other number. */
private fun isPhone(text: String, called: Boolean, numbered: Boolean): Boolean {
    val digits = text.filter(Char::isDigit)
    if (digits.toSet().size == 1) return false
    if (text.startsWith("+")) return digits.length in 8..15
    if (called) return digits.length in 7..13
    if (numbered) return false
    return when (digits.length) {
        // An Indian mobile number, or ten digits set apart the way a phone number is.
        10 -> digits[0] in '6'..'9' || Regex("""\(?\d{3}\)?[ -]\d{3}[ -]\d{4}""").matches(text)
        11 -> digits[0] == '0' || digits.startsWith("1800")
        else -> false
    }
}
