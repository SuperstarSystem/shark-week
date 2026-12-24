package dev.alinanova.tidalwatch.core.tips

/** A model that can write the tips: its id, and the name Anthropic gives it. */
data class ModelChoice(val id: String, val name: String)

/** Which sentence goes with the choice of model. The words are string resources in :app. */
enum class ModelsSentence {
  /** The key was refused when the list was asked for. */
  WRONG_KEY,
  /** The chooser was opened, there is no list to show, and none could be fetched. */
  NOT_LOADED,
}

/** What the model chooser shows. It is in :core for the same reason as [TipsState]. */
data class ModelChoices(
    /** In the order to show them. The stored model is always among them. */
    val choices: List<ModelChoice>,
    /** The id of the stored model. */
    val stored: String,
    /** False when a list is kept and the stored model is not in it. */
    val listed: Boolean,
    val sentence: ModelsSentence?,
)

/**
 * The choices made of the list that is [kept], empty when there is none, and the [stored] id. A
 * stored model that is not in the list comes first, under its id: the app never picks another for
 * the user. With no list nothing is known of it, so it is not marked as unlisted.
 */
fun modelChoices(
    kept: List<ModelChoice>,
    stored: String,
    sentence: ModelsSentence?,
): ModelChoices {
  val found = kept.any { it.id == stored }
  val choices = if (found) kept else listOf(ModelChoice(stored, stored)) + kept
  return ModelChoices(choices, stored, found || kept.isEmpty(), sentence)
}
