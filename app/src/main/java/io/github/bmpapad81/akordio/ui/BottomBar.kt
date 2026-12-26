package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.Tab
import io.github.bmpapad81.akordio.data.IconStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding

@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val p = LocalPalette.current
    val style = LocalIconStyle.current
    // a floating glass bar
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp).glass(p, RoundedCornerShape(30.dp))) {
            listOf(
                Tab.Home to (AppIconName.Songs to "Τραγούδια"),
                Tab.Tools to (AppIconName.Tuner to "Κούρδισμα"), Tab.Settings to (AppIconName.Settings to "Ρυθμίσεις"),
            ).forEach { (tab, v) ->
                val on = tab == current
                val tint = if (on) p.accent else p.muted
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        if (on && style == IconStyle.Filled) Modifier.clip(RoundedCornerShape(Corners.m)).background(p.accent.copy(alpha = 0.16f)).padding(horizontal = 16.dp, vertical = 3.dp)
                        else Modifier.padding(vertical = 3.dp)
                    ) { AppIcon(v.first, tint, 22.dp, active = on, description = null) }
                    Text(v.second, color = tint, fontSize = TextSizes.caption, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
