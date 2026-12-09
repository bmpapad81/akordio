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

@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val p = LocalPalette.current
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().height(64.dp).background(p.panel)) {
            listOf(
                Tab.Home to ("⌂" to "Αρχική"), Tab.Library to ("♥" to "Βιβλιοθήκη"),
                Tab.Tools to ("♩" to "Κούρδισμα"), Tab.Settings to ("" to "Ρυθμίσεις"),
            ).forEach { (tab, v) ->
                val on = tab == current
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (v.first.isEmpty()) {
                        Icon(Icons.Outlined.Settings, null, tint = if (on) p.accent else p.muted, modifier = Modifier.size(24.dp))
                    } else {
                        Text(v.first, color = if (on) p.accent else p.muted, fontSize = 20.sp)
                    }
                    Text(v.second, color = if (on) p.accent else p.muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
