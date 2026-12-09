package io.github.bmpapad81.akordio.data

import android.content.Context

/** 0 = follows the phone, 1 = dark, 2 = light. */
enum class ThemeMode { System, Dark, Light }

enum class Paper(val label: String, val width: Int, val height: Int) {
    A4("A4", 595, 842),
    Letter("Letter", 612, 792),
}

enum class TextSize(val label: String, val scale: Float) {
    Small("Μικρά", 0.88f),
    Normal("Κανονικά", 1f),
    Large("Μεγάλα", 1.2f),
}

data class Settings(
    val theme: ThemeMode = ThemeMode.System,
    val paper: Paper = Paper.A4,
    val textSize: TextSize = TextSize.Normal,
    /** Chord diagrams on the sheet. */
    val diagrams: Boolean = true,
    /** Look for lyrics on the internet when making a sheet. */
    val findLyrics: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings = Settings(
        theme = enumOr(prefs.getString("theme", null), ThemeMode.System),
        paper = enumOr(prefs.getString("paper", null), Paper.A4),
        textSize = enumOr(prefs.getString("textSize", null), TextSize.Normal),
        diagrams = prefs.getBoolean("diagrams", true),
        findLyrics = prefs.getBoolean("findLyrics", true),
    )

    fun save(s: Settings) {
        prefs.edit()
            .putString("theme", s.theme.name)
            .putString("paper", s.paper.name)
            .putString("textSize", s.textSize.name)
            .putBoolean("diagrams", s.diagrams)
            .putBoolean("findLyrics", s.findLyrics)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
