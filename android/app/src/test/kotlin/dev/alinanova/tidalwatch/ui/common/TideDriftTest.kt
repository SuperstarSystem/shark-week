package dev.alinanova.tidalwatch.ui.common

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.ComposeView
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

private const val FRAME_MILLIS = 16L
private const val NANOS_PER_MILLI = 1_000_000L

/**
 * The tide over time, on frames that the test sends itself: Compose's test rule cancels endless
 * animations, so the drift does not run under it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TideDriftTest {
  private val clock = BroadcastFrameClock()
  private var millis = 0L

  private fun frames(count: Int) {
    repeat(count) {
      Snapshot.sendApplyNotifications()
      millis += FRAME_MILLIS
      clock.sendFrame(millis * NANOS_PER_MILLI)
      shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MILLIS))
    }
  }

  private fun picture(view: View) =
      Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
        view.draw(Canvas(it))
      }

  /** Whether the picture changes over a second, with the animator scale at [scale]. */
  private fun moves(scale: Float): Boolean {
    val setting =
        object : MotionDurationScale {
          override val scaleFactor = scale
        }
    val context = Dispatchers.Unconfined + clock + setting
    val recomposer = Recomposer(context)
    val scope = CoroutineScope(context)
    scope.launch(start = CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    val view = ComposeView(activity)
    view.setParentCompositionContext(recomposer)
    view.setContent {
      TidalTheme(ThemeName.CLASSIC, dark = false) {
        Box(Modifier.fillMaxSize()) {
          TideBackground(1.0, enabled = true, Modifier.align(AbsoluteAlignment.BottomLeft))
        }
      }
    }
    activity.setContentView(view)
    frames(10)
    val first = picture(view)
    frames(60)
    val changed = !first.sameAs(picture(view))
    scope.cancel()
    return changed
  }

  @Test fun `the tide drifts`() = assertTrue(moves(1f))

  @Test fun `with animations removed the tide is still`() = assertFalse(moves(0f))
}
