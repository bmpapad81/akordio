package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.music.Music

/**
 * Guitar chord diagram: fret numbers on the left, x/o above the strings,
 * and a dot with the finger number (1 index … 4 little) where each finger presses.
 */
@Composable
fun ChordDiagram(chord: String, dot: Color, dotText: Color, cell: Dp = 16.dp, rowH: Dp = 20.dp) {
    val p = LocalPalette.current
    val shape = Music.shape(chord)
    if (shape == null) {
        Box(Modifier.size(cell * 6 + 11.dp, rowH * 4 + 16.dp), contentAlignment = Alignment.Center) {
            Text("—", color = p.muted)
        }
        return
    }
    val base = shape.baseFret
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Column(Modifier.width(8.dp)) {
            Box(Modifier.height(16.dp))
            for (f in base until base + 4) {
                Box(Modifier.height(rowH), contentAlignment = Alignment.CenterEnd) {
                    Text("$f", color = p.muted, fontSize = 10.sp, textAlign = TextAlign.End)
                }
            }
        }
        Column {
            Row(Modifier.height(12.dp)) {
                for (s in 0 until 6) {
                    val v = shape.frets[s]
                    Box(Modifier.width(cell), contentAlignment = Alignment.Center) {
                        Text(if (v < 0) "×" else if (v == 0) "○" else "", color = p.muted, fontSize = 10.sp, lineHeight = 12.sp)
                    }
                }
            }
            val nutHeight = if (base == 1) 4.dp else 1.5.dp
            Box(Modifier.width(cell * 6).height(nutHeight).background(if (base == 1) p.nut else p.string))
            for (r in 0 until 4) {
                val fret = base + r
                Row(Modifier.height(rowH)) {
                    for (s in 0 until 6) {
                        Box(
                            Modifier
                                .width(cell)
                                .height(rowH)
                                .drawBehind {
                                    val x = size.width / 2
                                    drawLine(p.string, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
                                    drawLine(p.string, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx())
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (shape.frets[s] == fret) {
                                Box(
                                    Modifier.size(cell - 1.dp).clip(CircleShape).background(dot),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val finger = shape.fingers[s]
                                    if (finger > 0) {
                                        Text("$finger", color = dotText, fontSize = 10.sp, fontWeight = FontWeight.Black, lineHeight = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
