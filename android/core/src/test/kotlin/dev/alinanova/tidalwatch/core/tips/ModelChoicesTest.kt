package dev.alinanova.tidalwatch.core.tips

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val NEW = ModelChoice("claude-new-2", "Claude New 2")
private val OLD = ModelChoice("claude-old-1", "Claude Old 1")

class ModelChoicesTest {
  @Test
  fun `a listed model leaves the list as it came`() {
    val choices = modelChoices(listOf(NEW, OLD), OLD.id, sentence = null)

    assertEquals(listOf(NEW, OLD), choices.choices)
    assertEquals(OLD.id, choices.stored)
    assertTrue(choices.listed)
  }

  @Test
  fun `a stored model that is not listed comes first, under its id, and marked`() {
    val choices = modelChoices(listOf(NEW, OLD), "claude-gone-0", sentence = null)

    assertEquals(
        listOf(ModelChoice("claude-gone-0", "claude-gone-0"), NEW, OLD),
        choices.choices,
    )
    assertFalse(choices.listed)
  }

  @Test
  fun `with no list the stored model is the only choice and is not marked`() {
    val choices = modelChoices(emptyList(), OLD.id, ModelsSentence.NOT_LOADED)

    assertEquals(listOf(ModelChoice(OLD.id, OLD.id)), choices.choices)
    assertTrue(choices.listed)
    assertEquals(ModelsSentence.NOT_LOADED, choices.sentence)
  }
}
