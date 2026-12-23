package dev.alinanova.tidalwatch.core.model

/**
 * When to nudge the user to log. [key] is the web app's word for it and [label] is what its
 * settings show.
 */
enum class CheckinMode(val key: String, val label: String) {
  OFF("off", "Off"),
  SHARK("shark", "During shark week"),
  MORE("more", "During shark week + now and then"),
  ;

  companion object {
    fun fromKey(key: String): CheckinMode? = entries.firstOrNull { it.key == key }
  }
}
