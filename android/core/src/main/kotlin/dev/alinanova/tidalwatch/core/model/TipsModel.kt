package dev.alinanova.tidalwatch.core.model

/** The Claude model that writes the tips. [key] is its name in the request and in a backup. */
enum class TipsModel(val key: String) {
  OPUS("claude-opus-5-5"),
  SONNET("claude-sonnet-5-5"),
  HAIKU("claude-haiku-5-5"),
  ;

  companion object {
    fun fromKey(key: String): TipsModel? = entries.firstOrNull { it.key == key }
  }
}
