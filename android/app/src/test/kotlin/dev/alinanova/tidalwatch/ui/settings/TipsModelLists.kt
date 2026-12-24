package dev.alinanova.tidalwatch.ui.settings

import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import dev.alinanova.tidalwatch.core.tips.ModelChoices
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
import dev.alinanova.tidalwatch.core.tips.modelChoices

/** Made-up lists of models for the tests of the Tips card, newest first. */
internal object TipsModelLists {
  val list =
      listOf(
          ModelChoice("claude-fable-5-2", "Claude Fable 5.2"),
          ModelChoice("claude-opus-5-6", "Claude Opus 5.6"),
          ModelChoice("claude-sonnet-5-6", "Claude Sonnet 5.6"),
          ModelChoice("claude-haiku-5-5", "Claude Haiku 5.5"),
          ModelChoice(DEFAULT_TIPS_MODEL, "Claude Opus 5.5"),
      )

  /** With a name longer than any yet, to see that it wraps. */
  val longName =
      listOf(ModelChoice("claude-long-1", "Claude Sonnet 5.6 with a much longer name than usual")) +
          list

  fun of(
      kept: List<ModelChoice> = list,
      stored: String = DEFAULT_TIPS_MODEL,
      sentence: ModelsSentence? = null,
  ): ModelChoices = modelChoices(kept, stored, sentence)

  /** The stored model is one the list no longer has. */
  val unlisted = of(stored = "claude-sonnet-4-6")
}
