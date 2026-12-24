package dev.alinanova.tidalwatch.core.model

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModelIdTest {
  @Test
  fun saneIdsAreTaken() {
    for (id in SANE_MODEL_IDS) assertTrue(isModelId(id), id)
  }

  @Test
  fun whatIsNotTheShapeOfAnIdIsNot() {
    for (id in BAD_MODEL_IDS) assertFalse(isModelId(id), id)
  }
}
