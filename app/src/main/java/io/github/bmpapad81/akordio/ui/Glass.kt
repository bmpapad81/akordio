package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** A see-through card, like frosted glass over the coloured background of the main tabs. */
fun Modifier.glass(p: Palette, shape: Shape): Modifier =
    clip(shape)
        .background(if (p.dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.62f))
        .border(1.dp, glassEdge(p), shape)

fun glassEdge(p: Palette): Color = if (p.dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

/** The background of the main tabs: the theme colour with two soft glows, one of them the accent. */
fun Modifier.glowBackground(p: Palette): Modifier =
    background(p.bg).drawBehind {
        drawRect(
            Brush.radialGradient(
                listOf(p.accent.copy(alpha = if (p.dark) 0.20f else 0.14f), Color.Transparent),
                center = Offset(size.width * 0.15f, size.height * 0.04f),
                radius = size.width * 0.95f,
            )
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0xFF8B5CF6).copy(alpha = if (p.dark) 0.15f else 0.09f), Color.Transparent),
                center = Offset(size.width * 0.95f, size.height * 0.62f),
                radius = size.width * 0.9f,
            )
        )
    }
