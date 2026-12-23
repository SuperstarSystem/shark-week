package dev.alinanova.tidalwatch.ui.common

private const val NAME_LENGTH = 40

/**
 * The name of a symptom or a thing of the user's own, as it is kept: the web app's `trim().slice(0,
 * 40)`, but never half of a two-part character. Empty when there is nothing to add.
 */
internal fun ownName(text: String): String {
  val name = text.trim().take(NAME_LENGTH)
  return if (name.lastOrNull()?.isHighSurrogate() == true) name.dropLast(1) else name
}
