package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class TidalCardTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun the_card_has_a_line_around_it() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC, dark = false) {
        TidalCard(Modifier.testTag("card").size(200.dp, 100.dp)) {}
      }
    }

    val pixels = compose.onNodeWithTag("card").captureToImage().toPixelMap()
    val colors = colorSchemeFor(ThemeName.CLASSIC, dark = false)
    val line = colors.outlineVariant.hex()
    val x = pixels.width / 2
    val y = pixels.height / 2
    // The middle of each side; the corners are rounded.
    val sides =
        listOf(
            pixels[x, 0],
            pixels[x, pixels.height - 1],
            pixels[0, y],
            pixels[pixels.width - 1, y],
        )
    assertEquals(List(4) { line }, sides.map { it.hex() })
    assertEquals(colors.surfaceContainerLow.hex(), pixels[x, y].hex())
  }
}
