package com.storagetinder.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.storagetinder.app.ui.theme.LocalExtendedColors

/**
 * Liquid transparent glass surface combining Material 3 tonal tinting
 * with a luminous top-left to bottom-right specular hairline border.
 */
@Composable
fun LiquidGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    backgroundColor: Color? = null,
    borderWidth: Dp = 1.dp,
    accentBorder: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val extended = LocalExtendedColors.current
    val fill = backgroundColor ?: extended.glassSurface
    val borderBrush = if (accentBorder != null) {
        Brush.linearGradient(
            listOf(
                accentBorder.copy(alpha = 0.72f),
                accentBorder.copy(alpha = 0.24f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                extended.glassBorderTop,
                extended.glassBorderBottom
            )
        )
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = fill,
        border = BorderStroke(borderWidth, borderBrush)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.06f),
                        Color.Transparent
                    )
                )
            ),
            content = content
        )
    }
}
