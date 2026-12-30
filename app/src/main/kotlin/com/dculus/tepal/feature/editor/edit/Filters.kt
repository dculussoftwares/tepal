package com.dculus.tepal.feature.editor.edit

/** The ready-made looks. [key] is what is remembered, so entries may be reordered or renamed freely. */
enum class Filter(val key: String, private val matrix: FloatArray?) {
    None("none", null),
    Vivid("vivid", grade(saturation = 1.35f, contrast = 1.1f)),
    Warm("warm", grade(red = 1.08f, green = 1.02f, blue = 0.9f)),
    Cool("cool", grade(red = 0.92f, blue = 1.1f)),
    Soft("soft", grade(red = 1.03f, contrast = 0.88f, lift = 8f)),
    Fade("fade", grade(saturation = 0.75f, contrast = 0.8f, lift = 14f)),
    Mono("mono", grade(saturation = 0f)),
    Silver("silver", grade(saturation = 0f, contrast = 0.85f, lift = 20f)),
    Noir("noir", grade(saturation = 0f, contrast = 1.4f, lift = -8f)),
    Sepia(
        "sepia",
        floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    ;

    /** This look at [strength] percent: a straight blend between no change and the whole look. Null when unchanged. */
    fun colorMatrix(strength: Int): FloatArray? {
        val full = matrix ?: return null
        if (strength <= 0) return null
        val share = strength.coerceAtMost(MAX_STRENGTH) / MAX_STRENGTH.toFloat()
        return FloatArray(20) {
            val unchanged = if (it % 6 == 0) 1f else 0f
            unchanged + (full[it] - unchanged) * share
        }
    }

    companion object {
        const val MAX_STRENGTH = 100

        fun of(key: String) = entries.firstOrNull { it.key == key } ?: None
    }
}

/** Saturation, then contrast around middle grey, then a tint of each channel and a lift of the whole. */
private fun grade(
    red: Float = 1f,
    green: Float = 1f,
    blue: Float = 1f,
    saturation: Float = 1f,
    contrast: Float = 1f,
    lift: Float = 0f,
): FloatArray {
    val luma = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
    val matrix = FloatArray(20)
    floatArrayOf(red, green, blue).forEachIndexed { row, tint ->
        for (column in 0..2) {
            val grey = (1 - saturation) * luma[column]
            matrix[row * 5 + column] = tint * contrast * (if (row == column) grey + saturation else grey)
        }
        matrix[row * 5 + 4] = tint * 127.5f * (1 - contrast) + lift
    }
    matrix[18] = 1f
    return matrix
}
