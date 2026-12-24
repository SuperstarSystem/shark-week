package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntSize
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A tap must not move the chips about, or a second quick tap can land on another one. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h2000dp-420dpi")
class ChipsTest(private val large: Boolean) {
  @get:Rule(order = 0) val fontSize = fontSizeRule { large }

  @get:Rule(order = 1) val compose = createComposeRule()

  private val names = listOf("gas", "headache", "wanting salty things and then sweet one")

  private fun size(label: String): IntSize = compose.onNodeWithText(label).fetchSemanticsNode().size

  @Test
  fun `a chip is as large selected as not`() {
    var selected by mutableStateOf(false)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        Column {
          ChipRow { for (name in names) SymptomChip(name, selected, {}) }
          FlowChips(FlowLevel.MEDIUM.takeIf { selected }, {})
        }
      }
    }
    val labels = names + FlowLevel.MEDIUM.key
    val before = labels.map(::size)

    selected = true
    compose.waitForIdle()

    assertEquals(before, labels.map(::size))
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "large font: {0}")
    fun fonts(): List<Boolean> = listOf(false, true)
  }
}
