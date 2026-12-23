package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class ButtonRowTest {
  @get:Rule val compose = createComposeRule()

  private fun show(width: Int) = compose.setContent {
    ButtonRow(Modifier.width(width.dp)) {
      Button({}) { Text("Shark week started") }
      Button({}) { Text("Log today") }
    }
  }

  private fun bounds(text: String) = compose.onNodeWithText(text).getBoundsInRoot()

  @Test
  fun `with room the buttons are side by side and alike`() {
    show(400)

    assertEquals(bounds("Shark week started").top, bounds("Log today").top)
    assertEquals(bounds("Shark week started").width, bounds("Log today").width)
  }

  @Test
  fun `without room they stack, each the whole width`() {
    show(260)

    assertTrue(bounds("Log today").top > bounds("Shark week started").bottom - 1.dp)
    assertEquals(260f, bounds("Log today").width.value, 0.5f)
  }
}
