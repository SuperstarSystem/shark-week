package dev.alinanova.tidalwatch.core.model

/** When to nudge the user to log. [key] is the web app's word for it. */
enum class CheckinMode(val key: String) {
  OFF("off"),
  SHARK("shark"),
  MORE("more"),
  ;

  companion object {
    fun fromKey(key: String): CheckinMode? = entries.firstOrNull { it.key == key }
  }
}
