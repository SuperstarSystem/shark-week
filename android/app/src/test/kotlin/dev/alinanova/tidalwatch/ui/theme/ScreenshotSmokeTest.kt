package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class ScreenshotSmokeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun text_on_a_surface() {
    compose.setContent { MaterialTheme { Surface { Text("Tidal Watch") } } }

    compose.onRoot().captureRoboImage("smoke.png", SCREENSHOT_OPTIONS)
  }
}
