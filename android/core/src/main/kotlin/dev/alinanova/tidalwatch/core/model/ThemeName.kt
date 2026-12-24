package dev.alinanova.tidalwatch.core.model

/** A colour theme. [key] is the web app's, except for [WALLPAPER], which only this app has. */
enum class ThemeName(val key: String) {
  CLASSIC("classic"),
  OCEAN("ocean"),
  PURPLE("purple"),
  KELP("kelp"),
  TRANS("trans"),
  NONBINARY("nonbinary"),
  AGENDER("agender"),
  WALLPAPER("wallpaper"),
  ;

  companion object {
    fun fromKey(key: String): ThemeName? = entries.firstOrNull { it.key == key }
  }
}
