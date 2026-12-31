package com.dculus.tepal.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/** The design's fully round button. It grows with large text rather than cutting it off. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    border: BorderStroke? = null,
    enabled: Boolean = true,
    minHeight: Dp = TepalSizes.ButtonHeight,
    textSize: TextUnit = TextUnit.Unspecified,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        border = border,
        colors = colors,
        contentPadding = PaddingValues(horizontal = TepalSizes.ButtonPadding, vertical = TepalSizes.Space8),
        modifier = modifier.heightIn(min = minHeight),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(TepalSizes.ButtonIcon))
            Spacer(Modifier.width(TepalSizes.Space8))
        }
        Text(text, fontSize = textSize, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

object PillButtonColors {
    @Composable
    fun of(content: Color, container: Color = Color.Transparent): ButtonColors =
        ButtonDefaults.buttonColors(containerColor = container, contentColor = content)

    /** The quieter second choice. */
    @Composable
    fun soft(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )

    /** The main button on the hero colour: the first screens and the Clean up card. */
    @Composable
    fun onHero(): ButtonColors = with(LocalTepalPalette.current) {
        ButtonColors(
            containerColor = heroButton,
            contentColor = onHeroButton,
            disabledContainerColor = heroButton,
            disabledContentColor = mutedOnHeroCard,
        )
    }

    /** A button that is only words, on the hero colour. */
    @Composable
    fun textOnHero(): ButtonColors = with(LocalTepalPalette.current) {
        ButtonColors(
            containerColor = Color.Transparent,
            contentColor = onHero,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = onHero,
        )
    }
}
