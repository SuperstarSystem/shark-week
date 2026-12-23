package dev.alinanova.tidalwatch.core.model

/** How heavy a day was. [key] is the web app's word for it. */
enum class FlowLevel(val key: String) {
  NONE("none"),
  SPOTTING("spotting"),
  LIGHT("light"),
  MEDIUM("medium"),
  HEAVY("heavy"),
  ;

  companion object {
    fun fromKey(key: String): FlowLevel? = entries.firstOrNull { it.key == key }
  }
}
