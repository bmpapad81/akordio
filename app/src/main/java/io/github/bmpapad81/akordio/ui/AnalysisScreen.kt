package io.github.bmpapad81.akordio.ui

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.data.SongItem

@Composable
fun AnalysisScreen(vm: MainViewModel, item: SongItem) {
    val p = LocalPalette.current
    val st by vm.analysis.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.minimumInteractiveComponentSize().size(44.dp).clip(CircleShape).background(p.panel).clickable { vm.back() },
                contentAlignment = Alignment.Center,
            ) { AppIcon(AppIconName.Back, p.text, 22.dp) }
            Spacer(Modifier.width(12.dp))
            Text("Ανάλυση τραγουδιού", color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(Corners.m)).background(p.panel2)
        ) {
            if (item.thumbnail != null) {
                AsyncImage(item.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column {
            Text(st.title.ifEmpty { item.title.ifEmpty { "Βρίσκω το τραγούδι…" } }, color = p.text, fontSize = TextSizes.headline, fontWeight = FontWeight.Black)
            Text(st.artist.ifEmpty { item.artist } + "  ·  πρώτη φορά που ανοίγει", color = p.muted, fontSize = TextSizes.body)
        }
        Step("Ανάγνωση ήχου από το YouTube", 0, st.step, st.fraction, "Μόνο στη μνήμη, δεν αποθηκεύεται")
        Step("Εύρεση ρυθμού", 1, st.step, st.fraction, st.bpm?.let { "%.0f BPM".format(it) })
        Step("Αναγνώριση συγχορδιών", 2, st.step, st.fraction, null)
        Step("Τονικότητα", 3, st.step, st.fraction, null)
        st.retryIn?.let { secs ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).background(p.panel)
                    .border(1.dp, p.warn, RoundedCornerShape(Corners.m)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Το YouTube σταμάτησε προσωρινά τις αιτήσεις", color = p.text,
                    fontSize = TextSizes.body, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Ξαναδοκιμάζω μόνος μου σε ${secs / 60}:${"%02d".format(secs % 60)} · ή άλλαξε σε δεδομένα κινητού",
                        color = p.muted, fontSize = TextSizes.small, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Τώρα", color = p.onAccent, fontWeight = FontWeight.Bold,
                        modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.m)).background(p.accent)
                            .clickable { vm.retryAnalysisNow() }.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
        st.error?.let {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).background(p.panel).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val blockedNet = it == io.github.bmpapad81.akordio.BLOCKED_TEXT
                Text(if (blockedNet) it else "Κάτι πήγε στραβά: $it", color = p.text, fontSize = TextSizes.body)
                if (!blockedNet) Text(
                    "Αν το YouTube άλλαξε κάτι, μπορεί να χρειάζεται νέα έκδοση της εφαρμογής.",
                    color = p.muted, fontSize = TextSizes.small
                )
                Text(
                    "Δοκίμασε ξανά", color = p.onAccent, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(Corners.m)).background(p.accent)
                        .clickable { vm.open(item) }.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (st.error == null) {
            Text(
                "Μπορείς να γυρίσεις πίσω: η ανάλυση συνεχίζει και το τραγούδι σε περιμένει στα Τραγούδια.",
                color = p.muted, fontSize = TextSizes.small,
            )
            Text(
                "Ακύρωση", color = p.danger,
                fontSize = TextSizes.body, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(Corners.m))
                    .clickable { vm.cancelAnalysis() }.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
        Text("Κάθε τραγούδι αναλύεται μία φορά. Την επόμενη φορά ανοίγει αμέσως.", color = p.dim, fontSize = TextSizes.caption)
    }
}

@Composable
private fun Step(title: String, index: Int, current: Int, fraction: Float, hint: String?) {
    val p = LocalPalette.current
    val done = current > index
    val active = current == index
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m))
            .background(if (active) p.panel2 else p.panel)
            .border(1.dp, if (active) p.accent else p.line, RoundedCornerShape(Corners.m))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (done) p.accentSoft else p.panel),
            contentAlignment = Alignment.Center
        ) {
            when {
                done -> Text("✓", color = p.accent, fontWeight = FontWeight.Black)
                active -> CircularProgressIndicator(Modifier.size(20.dp), color = p.accent, strokeWidth = 3.dp)
                else -> Box(Modifier.size(20.dp).border(2.dp, p.line, CircleShape))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (current >= index) p.text else p.muted, fontSize = TextSizes.body, fontWeight = FontWeight.Medium)
            if (active) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = p.accent, trackColor = p.line
                )
            } else if (done && hint != null) {
                Text(hint, color = p.muted, fontSize = TextSizes.small)
            } else if (!done && hint != null && index == 0) {
                Text(hint, color = p.muted, fontSize = TextSizes.small)
            }
        }
    }
}
