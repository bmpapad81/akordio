package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.data.IconStyle

/** Icons drawn by the app itself, in four looks chosen in Settings. */
enum class AppIconName(val spoken: String?) {
    Home("Αρχική"), Library("Βιβλιοθήκη"), Songs("Τραγούδια"), Tuner("Κούρδισμα"), Settings("Ρυθμίσεις"),
    Back("Πίσω"), Heart("Αγαπημένο"), More("Περισσότερα"), Replay10("Πίσω 10 δευτερόλεπτα"), Forward10("Μπροστά 10 δευτερόλεπτα"),
    Play("Αναπαραγωγή"), Pause("Παύση"), Search("Αναζήτηση"), Close("Κλείσιμο"), Plus("Προσθήκη"), Share("Κοινοποίηση"),
    Trash("Διαγραφή"), Shuffle("Τυχαία σειρά"), Pdf("PDF"), Refresh("Άλλο"), Grip("Μετακίνηση"), Link("Σύνδεσμος"),
    Edit("Επεξεργασία"), Hide("Απόκρυψη"), Show("Εμφάνιση"),
}

private const val GEAR =
    "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z"

private val PATHS = mapOf(
    "home" to "M4 11 12 4l8 7v9h-5v-6H9v6H4z",
    "heart" to "M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z",
    "fork" to "M8.5 3v7a3.5 3.5 0 0 0 7 0V3M12 13.5V21",
    "gear" to GEAR,
    "pick" to "M12 3c4.6 0 7.6 2.2 7.6 5.6 0 4.6-4.2 9.6-7.6 12.4-3.4-2.8-7.6-7.8-7.6-12.4C4.4 5.2 7.4 3 12 3z",
    "vinyl" to "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 6a3 3 0 1 1 0 6 3 3 0 0 1 0-6z",
    "back" to "M15 18l-6-6 6-6",
    "replay" to "M4 12a8 8 0 1 0 2.3-5.6M4 3v4h4",
    "forward" to "M20 12a8 8 0 1 1-2.3-5.6M20 3v4h-4",
    "play" to "M7 4.5v15l12.5-7.5z",
    "pause" to "M6 5h4v14H6zM14 5h4v14h-4z",
    "note" to "M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z",
    "search" to "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM20 20l-4-4",
    "close" to "M6 6l12 12M18 6 6 18",
    "plus" to "M12 5v14M5 12h14",
    "share" to "M12 3v12M7 8l5-5 5 5M5 14v5h14v-5",
    "trash" to "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13",
    "shuffle" to "M3 7h4l10 10h4M3 17h4l3-3M14 10l3-3h4M18 4l3 3-3 3M18 14l3 3-3 3",
    "doc" to "M6 3h8l4 4v14H6zM14 3v4h4M9 13h6M9 17h6",
    "grip" to "M5 9h14M5 15h14",
    "link" to "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1",
    "edit" to "M4 20h4L19 9l-4-4L4 16zM13 7l4 4",
    "eye" to "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z",
    "eyeoff" to "M3 3l18 18M10.6 5.1A10.6 10.6 0 0 1 12 5c6.4 0 10 7 10 7a17 17 0 0 1-3.2 4.1M6.6 6.6C3.8 8.4 2 12 2 12s3.6 7 10 7a9.7 9.7 0 0 0 5.4-1.6M9.9 9.9a3 3 0 0 0 4.2 4.2",
)

/** Paths that are lines only and cannot be filled. */
private val LINE_ONLY = setOf("fork", "back", "replay", "forward", "note", "search", "close", "plus", "share", "trash", "shuffle", "doc", "grip", "link", "edit", "eye", "eyeoff")

private fun pathFor(name: AppIconName, style: IconStyle): String = when (name) {
    AppIconName.Home -> if (style == IconStyle.Music) "pick" else "home"
    AppIconName.Library -> if (style == IconStyle.Music) "vinyl" else "heart"
    AppIconName.Songs -> if (style == IconStyle.Music) "vinyl" else "note"
    AppIconName.Search -> "search"
    AppIconName.Close -> "close"
    AppIconName.Plus -> "plus"
    AppIconName.Share -> "share"
    AppIconName.Trash -> "trash"
    AppIconName.Shuffle -> "shuffle"
    AppIconName.Pdf -> "doc"
    AppIconName.Refresh -> "forward"
    AppIconName.Grip -> "grip"
    AppIconName.Link -> "link"
    AppIconName.Edit -> "edit"
    AppIconName.Hide -> "eyeoff"
    AppIconName.Show -> "eye"
    AppIconName.Tuner -> "fork"
    AppIconName.Settings -> "gear"
    AppIconName.Back -> "back"
    AppIconName.Heart -> "heart"
    AppIconName.Replay10 -> "replay"
    AppIconName.Forward10 -> "forward"
    AppIconName.Play -> "play"
    AppIconName.Pause -> "pause"
    AppIconName.More -> ""
}

private enum class Paint { Stroke, Fill, Duo }

private fun build(key: String, paint: Paint): ImageVector {
    val b = ImageVector.Builder(key + paint, 24.dp, 24.dp, 24f, 24f)
    if (key == "") {
        for (y in listOf(5f, 12f, 19f)) {
            b.addPath(addPathNodes("M12 ${y - 1.8f}a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6z"), fill = SolidColor(Color.Black))
        }
        return b.build()
    }
    val nodes = addPathNodes(PATHS.getValue(key))
    val lineOnly = key in LINE_ONLY
    val solid = key == "play" || key == "pause"
    when {
        solid -> b.addPath(nodes, fill = SolidColor(Color.Black))
        paint == Paint.Fill && !lineOnly -> b.addPath(nodes, fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black), strokeLineWidth = 1.2f, strokeLineJoin = StrokeJoin.Round)
        else -> {
            if (paint == Paint.Duo && !lineOnly) b.addPath(nodes, fill = SolidColor(Color.Black), fillAlpha = 0.3f)
            b.addPath(
                nodes, stroke = SolidColor(Color.Black), strokeLineWidth = if (paint == Paint.Fill) 2.6f else 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }
    return b.build()
}

private val cache = HashMap<String, ImageVector>()

/**
 * One icon in the chosen style. [active] fills it in the "Γεμάτο" style (the tab you are on);
 * [filled] forces a filled look (e.g. the heart of a favourite).
 */
@Composable
fun AppIcon(
    name: AppIconName,
    tint: Color,
    size: Dp = 24.dp,
    active: Boolean = false,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
    /** What TalkBack says; by default the usual meaning of the icon, null for none. */
    description: String? = name.spoken,
) {
    val style = LocalIconStyle.current
    val key = pathFor(name, style)
    val paint = when {
        filled -> Paint.Fill
        style == IconStyle.Filled && active -> Paint.Fill
        style == IconStyle.Duo || style == IconStyle.Music -> Paint.Duo
        else -> Paint.Stroke
    }
    val vector = remember(key, paint) { synchronized(cache) { cache.getOrPut(key + paint) { build(key, paint) } } }
    if (name == AppIconName.Replay10 || name == AppIconName.Forward10) {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(vector, description, tint = tint, modifier = Modifier.size(size))
            Text("10", color = tint, fontSize = (size.value * 0.3f).sp, fontWeight = FontWeight.Bold)
        }
    } else {
        Icon(vector, description, tint = tint, modifier = modifier.size(size))
    }
}
