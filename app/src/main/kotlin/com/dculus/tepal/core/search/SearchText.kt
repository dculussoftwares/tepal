package com.dculus.tepal.core.search

import java.text.Normalizer

/**
 * The words of [text], ready to compare: lower case, accents gone, digits as 0 to 9. Anything that is not a letter,
 * a digit or a mark ends a word. Marks stay, because in Tamil and many other scripts the vowels are marks.
 */
internal fun wordsOf(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val plain = if (text.all { it.code < 128 }) text else Normalizer.normalize(text, Normalizer.Form.NFD)
    val words = ArrayList<String>(4)
    val word = StringBuilder()
    var i = 0
    while (i < plain.length) {
        val point = plain.codePointAt(i)
        i += Character.charCount(point)
        when {
            // Latin, Greek and Cyrillic accents, and the invisible joiners and apostrophes inside a word.
            point in 0x300..0x36F || point == 0x200C || point == 0x200D -> Unit
            point == '\''.code || point == 0x2019 -> Unit
            Character.isDigit(point) -> word.append(Character.digit(point, 10))
            Character.isLetter(point) || isMark(point) -> addLetter(word, Character.toLowerCase(point))
            else -> if (word.isNotEmpty()) {
                words += word.toString()
                word.setLength(0)
            }
        }
    }
    if (word.isNotEmpty()) words += word.toString()
    return words
}

private fun isMark(point: Int): Boolean {
    val type = Character.getType(point).toByte()
    return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
}

/** The few accented letters Unicode does not take apart. */
private fun addLetter(word: StringBuilder, point: Int) {
    when (point) {
        'ø'.code -> word.append('o')
        'ł'.code -> word.append('l')
        'đ'.code -> word.append('d')
        'ħ'.code -> word.append('h')
        'ı'.code -> word.append('i')
        'ß'.code -> word.append("ss")
        else -> word.appendCodePoint(point)
    }
}
