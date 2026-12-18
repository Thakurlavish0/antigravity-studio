package com.antigravity.studio.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ambient atmospheric gradient backdrop behind the app so translucent Glass UI
 * surfaces have luminous depth without hurting text contrast or scrolling smoothness.
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = LocalGlassTokens.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.backdropBase)
            .drawBehind {
                val w = size.width
                val h = size.height
                // Top-left electric indigo aurora orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.orbPrimary, Color.Transparent),
                        center = Offset(w * 0.14f, h * 0.10f),
                        radius = maxOf(w, h) * 0.58f,
                    ),
                    radius = maxOf(w, h) * 0.58f,
                    center = Offset(w * 0.14f, h * 0.10f),
                )
                // Upper-right luminous cyan orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.orbSecondary, Color.Transparent),
                        center = Offset(w * 0.90f, h * 0.24f),
                        radius = maxOf(w, h) * 0.48f,
                    ),
                    radius = maxOf(w, h) * 0.48f,
                    center = Offset(w * 0.90f, h * 0.24f),
                )
                // Bottom-center subtle violet ambient glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.orbTertiary, Color.Transparent),
                        center = Offset(w * 0.45f, h * 0.92f),
                        radius = maxOf(w, h) * 0.54f,
                    ),
                    radius = maxOf(w, h) * 0.54f,
                    center = Offset(w * 0.45f, h * 0.92f),
                )
            },
        content = content,
    )
}

/**
 * Applies a frosted glass panel treatment (translucent fill, subtle top sheen,
 * and 1dp specular light-to-shadow gradient border) that preserves >= 4.5:1 text contrast.
 */
fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(18.dp),
    elevated: Boolean = false,
    borderWidth: Dp = 1.dp,
): Modifier = composed {
    val glass = LocalGlassTokens.current
    val fill = if (elevated) glass.panelElevatedFill else glass.panelFill
    this
        .clip(shape)
        .background(color = fill, shape = shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    glass.innerSheen,
                    Color.Transparent,
                ),
            ),
            shape = shape,
        )
        .border(
            width = borderWidth,
            brush = Brush.verticalGradient(
                colors = listOf(
                    glass.borderTop,
                    glass.borderBottom,
                ),
            ),
            shape = shape,
        )
}

/**
 * Frosted glass chrome bar modifier for TopAppBars, NavigationBars, and floating composers.
 */
fun Modifier.glassBar(
    shape: Shape = RoundedCornerShape(0.dp),
): Modifier = composed {
    val glass = LocalGlassTokens.current
    this
        .clip(shape)
        .background(color = glass.barFill, shape = shape)
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(glass.borderTop, glass.borderBottom),
            ),
            shape = shape,
        )
}
