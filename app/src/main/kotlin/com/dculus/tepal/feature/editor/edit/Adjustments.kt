package com.dculus.tepal.feature.editor.edit

/** The four sliders, each from [MIN] to [MAX] with 0 changing nothing. */
data class Adjustments(val brightness: Int = 0, val contrast: Int = 0, val warmth: Int = 0, val colour: Int = 0) {
    val isNone: Boolean get() = this == None

    operator fun get(tool: AdjustTool) = when (tool) {
        AdjustTool.Brightness -> brightness
        AdjustTool.Contrast -> contrast
        AdjustTool.Warmth -> warmth
        AdjustTool.Colour -> colour
    }

    fun with(tool: AdjustTool, value: Int): Adjustments {
        val bounded = value.coerceIn(MIN, MAX)
        return when (tool) {
            AdjustTool.Brightness -> copy(brightness = bounded)
            AdjustTool.Contrast -> copy(contrast = bounded)
            AdjustTool.Warmth -> copy(warmth = bounded)
            AdjustTool.Colour -> copy(colour = bounded)
        }
    }

    /**
     * A 4 x 5 colour matrix for Android's ColorMatrix, working on 0..255 values. The preview and the saved file both
     * use it, which is what makes them match. Null when nothing changes.
     */
    fun colorMatrix(): FloatArray? {
        if (isNone) return null
        val light = 1 + brightness / 100f
        val spread = 1 + contrast / 100f
        val saturation = 1 + colour / 50f
        val red = 1 + warmth / WARMTH_SCALE
        val blue = 1 - warmth / WARMTH_SCALE

        // Brightness, then contrast around middle grey, then saturation, then warmth.
        val gain = light * spread
        val offset = MIDDLE * (1 - spread)
        val matrix = FloatArray(20)
        floatArrayOf(red, 1f, blue).forEachIndexed { row, tint ->
            for (column in 0..2) {
                val grey = (1 - saturation) * LUMA[column]
                val mix = if (row == column) grey + saturation else grey
                matrix[row * 5 + column] = tint * mix * gain
            }
            // Saturation leaves an equal offset on all three channels unchanged.
            matrix[row * 5 + 4] = tint * offset
        }
        matrix[18] = 1f
        return matrix
    }

    companion object {
        const val MIN = -50
        const val MAX = 50
        val None = Adjustments()
        private const val MIDDLE = 127.5f
        private const val WARMTH_SCALE = 250f
        private val LUMA = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
    }
}

enum class AdjustTool { Brightness, Contrast, Warmth, Colour }
