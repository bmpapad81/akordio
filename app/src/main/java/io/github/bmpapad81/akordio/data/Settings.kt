package io.github.bmpapad81.akordio.data

import android.content.Context
import io.github.bmpapad81.akordio.music.Instrument
import kotlinx.serialization.Serializable

/** Colour themes. System/Dark/Light/Oled are Papyros; the rest are extra looks. */
enum class ThemeMode(val label: String, val short: String) {
    System("Papyros (όπως το κινητό)", "Αυτόματο"),
    Dark("Papyros σκούρο", "Σκούρο"),
    Light("Papyros ανοιχτό", "Ανοιχτό"),
    Oled("Papyros μαύρο (OLED)", "Μαύρο"),
    MaterialYou("Material You", "Material You"),
    Aurora("Aurora", "Aurora"),
    Neon("Νέον", "Νέον"),
}

enum class Paper(val label: String, val width: Int, val height: Int) {
    A4("A4", 595, 842),
    Letter("Letter", 612, 792),
}

enum class TextSize(val label: String, val scale: Float) {
    Small("Μικρά", 0.88f),
    Normal("Κανονικά", 1f),
    Large("Μεγάλα", 1.2f),
}

/** When the next song is analysed while this one plays. */
enum class Prefetch(val label: String) { Always("Πάντα"), WifiOnly("Μόνο Wi-Fi"), Never("Όχι") }

enum class DiagramSize(val label: String, val scale: Float) {
    Small("Μικρά", 0.85f),
    Normal("Κανονικά", 1f),
    Large("Μεγάλα", 1.15f),
}

/** How new songs are analysed. */
enum class AnalysisMethod(val label: String) {
    Ai("Νέα (AI)"),
    Classic("Κλασική"),
}

/** The four looks for the icons inside the app. */
enum class IconStyle(val label: String) {
    Line("Γραμμή"),
    Filled("Γεμάτο"),
    Duo("Δίχρωμα"),
    Music("Μουσικά"),
}

@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.System,
    /** Index in the list of accent colours for the Papyros themes (0 = the Papyros green). */
    val accent: Int = 0,
    val iconStyle: IconStyle = IconStyle.Line,
    val instrument: Instrument = Instrument.Guitar,
    val leftHanded: Boolean = false,
    val diagramSize: DiagramSize = DiagramSize.Normal,
    /** Screen stays on while the song screen is open. */
    val keepScreenOn: Boolean = true,
    val paper: Paper = Paper.A4,
    val textSize: TextSize = TextSize.Normal,
    /** Chord diagrams on the sheet. */
    val diagrams: Boolean = true,
    /** Look for lyrics on the internet when making a sheet. */
    val findLyrics: Boolean = true,
    /** Look for a new version once a day. */
    val autoUpdate: Boolean = true,
    /** Monthly reminder to make a backup. */
    val backupReminder: Boolean = false,
    /** Chord recognition for new songs: the ChordMini model or the classic method. */
    val analysisMethod: AnalysisMethod = AnalysisMethod.Ai,
    /** Show the chords with their colour (Am7, Gsus4…) where the analysis found it. */
    val detailedChords: Boolean = false,
    /** After a song from YouTube, a related one, as YouTube does. */
    val autoNext: Boolean = true,
    val prefetch: Prefetch = Prefetch.WifiOnly,
    /** No mixes or other videos over 10 minutes as the next song. */
    val skipLong: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings = Settings(
        theme = enumOr(prefs.getString("theme", null), ThemeMode.System),
        accent = prefs.getInt("accent", 0),
        iconStyle = enumOr(prefs.getString("iconStyle", null), IconStyle.Line),
        instrument = enumOr(prefs.getString("instrument", null), Instrument.Guitar),
        leftHanded = prefs.getBoolean("leftHanded", false),
        diagramSize = enumOr(prefs.getString("diagramSize", null), DiagramSize.Normal),
        keepScreenOn = prefs.getBoolean("keepScreenOn", true),
        paper = enumOr(prefs.getString("paper", null), Paper.A4),
        textSize = enumOr(prefs.getString("textSize", null), TextSize.Normal),
        diagrams = prefs.getBoolean("diagrams", true),
        findLyrics = prefs.getBoolean("findLyrics", true),
        autoUpdate = prefs.getBoolean("autoUpdate", true),
        backupReminder = prefs.getBoolean("backupReminder", false),
        analysisMethod = enumOr(prefs.getString("analysisMethod", null), AnalysisMethod.Ai),
        detailedChords = prefs.getBoolean("detailedChords", false),
        autoNext = prefs.getBoolean("autoNext", true),
        prefetch = Prefetch.entries.firstOrNull { it.name == prefs.getString("prefetch", null) } ?: Prefetch.WifiOnly,
        skipLong = prefs.getBoolean("skipLong", true),
    )

    fun save(s: Settings) {
        prefs.edit()
            .putString("theme", s.theme.name)
            .putInt("accent", s.accent)
            .putString("iconStyle", s.iconStyle.name)
            .putString("instrument", s.instrument.name)
            .putBoolean("leftHanded", s.leftHanded)
            .putString("diagramSize", s.diagramSize.name)
            .putBoolean("keepScreenOn", s.keepScreenOn)
            .putString("paper", s.paper.name)
            .putString("textSize", s.textSize.name)
            .putBoolean("diagrams", s.diagrams)
            .putBoolean("findLyrics", s.findLyrics)
            .putBoolean("autoUpdate", s.autoUpdate)
            .putBoolean("backupReminder", s.backupReminder)
            .putString("analysisMethod", s.analysisMethod.name)
            .putBoolean("detailedChords", s.detailedChords)
            .putBoolean("autoNext", s.autoNext)
            .putString("prefetch", s.prefetch.name)
            .putBoolean("skipLong", s.skipLong)
            .apply()
    }

    var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdateCheck", 0L)
        set(v) = prefs.edit().putLong("lastUpdateCheck", v).apply()

    /** The newest version we already sent a notification about. */
    var notifiedVersion: String
        get() = prefs.getString("notifiedVersion", "") ?: ""
        set(v) = prefs.edit().putString("notifiedVersion", v).apply()

    var lastBackup: Long
        get() = prefs.getLong("lastBackup", 0L)
        set(v) = prefs.edit().putLong("lastBackup", v).apply()

    var lastBackupReminder: Long
        get() = prefs.getLong("lastBackupReminder", 0L)
        set(v) = prefs.edit().putLong("lastBackupReminder", v).apply()

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
