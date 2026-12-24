package dev.alinanova.tidalwatch.core.model

/**
 * How heavy a day was. [key] is the web app's word for it: what is stored, put in backups and sent
 * in the tips summary, the same in every language.
 */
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
