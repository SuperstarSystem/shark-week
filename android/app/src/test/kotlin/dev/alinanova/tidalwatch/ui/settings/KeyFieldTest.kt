package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A label too long for the field's top border: longer words, the largest font, 360dp. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rXA-w360dp")
class KeyFieldTest {
  @get:Rule(order = 0) val fontSize = fontSizeRule { true }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun `a long label is above the field, and still names it`() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { KeyField(TextFieldState(), "hint", {}) }
    }
    val label = RuntimeEnvironment.getApplication().getString(R.string.settings_key_label)

    val field = compose.onNode(hasSetTextAction())
    field.assert(hasText(label))
    val above = compose.onNode(hasText(label) and !hasSetTextAction(), true).fetchSemanticsNode()
    assertTrue(above.boundsInRoot.bottom <= field.fetchSemanticsNode().boundsInRoot.top)
  }
}
