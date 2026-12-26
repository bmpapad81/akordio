package io.github.bmpapad81.akordio.ui

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable

/** The on/off switch of the app, in the colours of the theme; the same everywhere. */
@Composable
fun AppSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Switch(
        checked = on, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = androidx.compose.ui.graphics.Color.White, checkedTrackColor = p.accent, checkedBorderColor = p.accent,
            uncheckedThumbColor = p.muted, uncheckedTrackColor = p.panel2, uncheckedBorderColor = p.line,
        ),
    )
}
