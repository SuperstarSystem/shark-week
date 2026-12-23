package dev.alinanova.tidalwatch.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** The numbers are what index.html's own `tidePath` and `applyTide` give, run in node. */
class TideShapeTest {
  private val at = listOf(0, 7, 40, 101, 160, 233, 320)

  private fun check(level: Double, vararg crests: List<Double>) {
    val layers = tideShape(level).layers
    crests.forEachIndexed { wave, expected ->
      assertEquals(TIDE_STEPS + 1, layers[wave].crest.size)
      // The web app writes each height with one decimal.
      at.forEachIndexed { i, step ->
        assertEquals(
            "wave $wave step $step",
            expected[i],
            layers[wave].crest[step].toDouble(),
            0.051,
        )
      }
    }
  }

  @Test
  fun `a low tide has round, low waves`() =
      check(
          0.1,
          listOf(55.0, 46.8, 55.0, 39.4, 55.0, 63.2, 55.0),
          listOf(45.1, 51.6, 50.5, 44.4, 45.1, 65.1, 45.1),
          listOf(60.9, 62.2, 60.9, 48.4, 60.9, 53.1, 60.9),
      )

  @Test
  fun `a rising tide sharpens`() =
      check(
          0.6,
          listOf(43.2, 43.4, 66.8, 48.8, 43.2, 55.8, 43.2),
          listOf(53.1, 60.5, 46.8, 48.9, 53.1, 68.1, 53.1),
          listOf(64.3, 61.1, 64.3, 49.8, 64.3, 59.4, 64.3),
      )

  @Test
  fun `a full tide has peaked waves`() =
      check(
          1.0,
          listOf(25.0, 41.3, 85.0, 69.1, 25.0, 41.3, 25.0),
          listOf(69.3, 75.5, 42.9, 60.0, 69.3, 69.0, 69.3),
          listOf(67.3, 56.7, 67.3, 54.6, 67.3, 69.8, 67.3),
      )

  @Test
  fun `height, opacity and drift follow the level`() {
    for ((level, expected) in
        listOf(0.1 to listOf(0.076f, 0.102f, 18.6f), 1.0 to listOf(0.22f, 0.3f, 6f))) {
      val shape = tideShape(level)
      val (height, opacity, seconds) = expected
      assertEquals(height, shape.height, 1e-4f)
      assertEquals(
          listOf(opacity, opacity * 0.7f, opacity * 0.5f),
          shape.layers.map { it.opacity },
      )
      assertEquals(seconds, shape.layers[0].seconds, 1e-3f)
      assertEquals(seconds * 1.35f, shape.layers[1].seconds, 1e-3f)
      assertEquals(seconds * 0.8f, shape.layers[2].seconds, 1e-3f)
      assertEquals(listOf(false, true, false), shape.layers.map { it.reversed })
    }
  }
}
