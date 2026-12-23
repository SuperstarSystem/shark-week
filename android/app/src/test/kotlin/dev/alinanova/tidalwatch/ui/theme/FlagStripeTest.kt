package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class FlagStripeTest {
  @get:Rule val compose = createComposeRule()

  private val flags =
      mapOf(
          ThemeName.TRANS to listOf("#5bcefa", "#f5a9b8", "#ffffff", "#f5a9b8", "#5bcefa"),
          ThemeName.NONBINARY to listOf("#fcf434", "#ffffff", "#9c59d1", "#2c2c2c"),
          ThemeName.AGENDER to
              listOf("#000000", "#b9b9b9", "#ffffff", "#b8f483", "#ffffff", "#b9b9b9", "#000000"),
      )

  /** Each stripe in a box of its own, 4 dp of red around it, so that the outline shows. */
  private fun show(themes: Collection<ThemeName>, around: Int) {
    compose.setContent {
      Column {
        for (theme in themes) {
          TidalTheme(theme, dark = false) {
            Box(Modifier.testTag(theme.name).background(Color.Red).padding(around.dp)) {
              FlagStripe(theme, if (around > 0) Modifier.width(280.dp) else Modifier)
            }
          }
        }
      }
    }
  }

  @Test
  fun the_three_flags_are_drawn_in_order_in_equal_stripes() {
    show(flags.keys, around = 4)

    for ((theme, colors) in flags) {
      val node = compose.onNodeWithTag(theme.name)
      node.assertWidthIsEqualTo(288.dp).assertHeightIsEqualTo(14.dp)
      val pixels = node.captureToImage().toPixelMap()
      val inset = with(compose.density) { 4.dp.roundToPx() }
      val width = with(compose.density) { 280.dp.roundToPx() }
      val middle = pixels.height / 2
      /** A pixel by its distance from the stripe's left end. */
      fun at(x: Int, y: Int = middle) = pixels[inset + x, y].hex()

      // Near both edges and in the middle of each stripe, so a wrong width shows.
      val stripe = width.toFloat() / colors.size
      val drawn =
          colors.indices.map { i ->
            listOf(i * stripe + 3, (i + 0.5f) * stripe, (i + 1) * stripe - 3).map {
              at(it.toInt())
            }
          }
      assertEquals(theme.name, colors.map { color -> List(3) { color } }, drawn)

      val outline = colorSchemeFor(theme, dark = false).outlineVariant.hex()
      // The 1 dp line lies just outside the stripe's 6 dp, above, below and at both ends.
      val height = with(compose.density) { 6.dp.roundToPx() }
      assertEquals(theme.name, outline, at(width / 2, inset - 1))
      assertEquals(theme.name, outline, at(width / 2, inset + height))
      assertEquals(theme.name, outline, at(-1))
      assertEquals(theme.name, outline, at(width))
      assertEquals(theme.name, "#ff0000", at(width / 2, 2))
      // A rounded end: the very corner of the stripe is not its colour.
      assertNotEquals(theme.name, colors.first(), at(0, inset))
    }
  }

  @Test
  fun the_other_themes_get_nothing_and_no_space() {
    val others = ThemeName.entries - flags.keys
    assertEquals(5, others.size)
    show(others, around = 0)

    for (theme in others) {
      compose.onNodeWithTag(theme.name).assertWidthIsEqualTo(0.dp).assertHeightIsEqualTo(0.dp)
    }
  }

  @Test
  fun a_screen_reader_finds_nothing() {
    show(flags.keys, around = 4)

    for (theme in flags.keys) {
      compose
          .onAllNodes(hasAnyAncestor(hasTestTag(theme.name)), useUnmergedTree = true)
          .assertCountEquals(0)
    }
  }
}
