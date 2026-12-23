package dev.alinanova.tidalwatch.core.model

/**
 * A colour theme. [key] and [label] are the web app's, except for [WALLPAPER], which only this app
 * has.
 */
enum class ThemeName(val key: String, val label: String) {
  CLASSIC("classic", "Classic"),
  OCEAN("ocean", "Ocean"),
  PURPLE("purple", "Purple"),
  KELP("kelp", "Kelp"),
  TRANS("trans", "Trans pride"),
  NONBINARY("nonbinary", "Non-binary"),
  AGENDER("agender", "Agender"),
  WALLPAPER("wallpaper", "Match my wallpaper"),
  ;

  companion object {
    fun fromKey(key: String): ThemeName? = entries.firstOrNull { it.key == key }
  }
}
