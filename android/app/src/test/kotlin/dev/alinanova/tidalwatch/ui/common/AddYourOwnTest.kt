package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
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
class AddYourOwnTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `focusing the field brings the whole row into view with room under it`() {
    lateinit var scroll: ScrollState
    compose.setContent {
      scroll = rememberScrollState()
      Column(Modifier.testTag("viewport").height(300.dp).verticalScroll(scroll)) {
        Spacer(Modifier.height(600.dp))
        Box(Modifier.testTag("row").fillMaxWidth()) {
          AddYourOwn(FieldLook(null, "Add your own"), {}, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(400.dp))
      }
    }
    // The row's lower edge flush with the viewport's, as with the keyboard open: the cursor is in
    // view, but the field's border and the button's foot are at the edge.
    fun roomUnderRow() =
        compose.onNodeWithTag("viewport").getBoundsInRoot().bottom -
            compose.onNodeWithTag("row").getUnclippedBoundsInRoot().bottom
    compose.waitForIdle()
    val overhang = (-roomUnderRow().value * compose.density.density).roundToInt()
    compose.runOnIdle { runBlocking { scroll.scrollTo(scroll.value + overhang) } }
    compose.waitForIdle()
    assertTrue("the row starts flush, was ${roomUnderRow()}", roomUnderRow().value < 1f)

    compose.onNodeWithTag("row").performClick()
    compose.waitForIdle()

    assertTrue("room under the row was ${roomUnderRow()}", roomUnderRow().value >= 15f)
  }
}
