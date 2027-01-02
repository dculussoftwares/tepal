package com.dculus.tepal.core.describe

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.Locale

/**
 * Cuts words into the numbered pieces the model knows, as CLIP by OpenAI does (MIT License, Copyright (c) 2021 OpenAI;
 * written anew here from its `simple_tokenizer.py`). [joins] has one pair of pieces a line, in the order in which they
 * are to be joined.
 *
 * The original also repairs text that was saved in the wrong encoding and reads codes of web pages like `&amp;`. Nobody
 * types those, so that is left out.
 */
internal class Pieces(joins: String) {
    private val numbers = HashMap<String, Int>(110_000)
    private val ranks = HashMap<Pair<String, String>, Int>(110_000)
    private val letters = lettersOfBytes()

    init {
        // The order of the published list: bytes that can be printed first, then the others.
        val single = PRINTABLE + (0..255).filter { it !in PRINTABLE }
        for (byte in single) numbers[letters[byte].toString()] = numbers.size
        for (byte in single) numbers[letters[byte] + END] = numbers.size
        for (line in joins.lineSequence()) {
            val space = line.indexOf(' ')
            if (space < 0) continue
            val pair = line.substring(0, space) to line.substring(space + 1)
            ranks[pair] = ranks.size
            numbers[pair.first + pair.second] = numbers.size
        }
        check(ranks.size == JOINS) { "The list of pieces is not whole" }
    }

    private val start = START_NUMBER
    private val stop = START_NUMBER + 1

    /** Always [LENGTH] numbers. What does not fit is left off, and the rest is filled with zeros. */
    fun of(text: String): IntArray {
        val all = IntArray(LENGTH)
        all[0] = start
        var at = 1
        words@ for (word in WORD.findAll(clean(text))) {
            for (piece in join(word.value)) {
                if (at == LENGTH - 1) break@words
                all[at++] = numbers.getValue(piece)
            }
        }
        all[at] = stop
        return all
    }

    private fun clean(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
        .replace(SINGLE_QUOTES, "'")
        .replace(DOUBLE_QUOTES, "\"")
        .replace(SPACES, " ")
        .trim()
        .lowercase(Locale.ROOT)

    private fun join(word: String): List<String> {
        val parts = ArrayList<String>()
        for (byte in word.toByteArray(StandardCharsets.UTF_8)) parts += letters[byte.toInt() and 0xFF].toString()
        parts[parts.lastIndex] += END
        while (parts.size > 1) {
            val next = (0 until parts.lastIndex).minBy { ranks[parts[it] to parts[it + 1]] ?: Int.MAX_VALUE }
            val first = parts[next]
            val second = parts[next + 1]
            if (first to second !in ranks) break
            var i = 0
            while (i < parts.lastIndex) {
                if (parts[i] == first && parts[i + 1] == second) {
                    parts[i] = first + second
                    parts.removeAt(i + 1)
                }
                i++
            }
        }
        return parts
    }

    companion object {
        const val LENGTH = 32
        private const val END = "</w>"
        private const val JOINS = 48_894
        private const val START_NUMBER = 2 * 256 + JOINS

        private val PRINTABLE = ('!'.code..'~'.code) + ('¡'.code..'¬'.code) + ('®'.code..'ÿ'.code)
        private val SINGLE_QUOTES = Regex("[\u2018-\u201B\u02BC]")
        private val DOUBLE_QUOTES = Regex("[\u201C-\u201F]")
        private val SPACES = Regex("""[\s\p{Z}]+""")
        private val WORD = Regex("""'s|'t|'re|'ve|'m|'ll|'d|\p{L}+|\p{N}|[^\s\p{Z}\p{L}\p{N}]+""")

        /** Every byte as a letter that can be seen, so that a piece is always plain text. */
        private fun lettersOfBytes(): CharArray {
            var next = 256
            return CharArray(256) { byte -> if (byte in PRINTABLE) byte.toChar() else (next++).toChar() }
        }

        fun from(file: ByteBuffer): Pieces = Pieces(StandardCharsets.UTF_8.decode(file.duplicate()).toString())
    }
}
