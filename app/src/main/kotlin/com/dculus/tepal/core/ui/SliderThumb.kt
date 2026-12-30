package com.dculus.tepal.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/** A dot in a box as tall as a finger needs. A slider can only be touched as high as its thumb and track are. */
@Composable
fun SliderThumb(size: Dp, color: Color) {
    Box(Modifier.height(TepalSizes.MinTouchTarget), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).background(color, CircleShape))
    }
}
