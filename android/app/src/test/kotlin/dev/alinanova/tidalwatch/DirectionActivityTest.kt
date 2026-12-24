package dev.alinanova.tidalwatch

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.remind.TestWorkManager
import java.security.Security
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

private const val TIMEOUT_MILLIS = 10_000L

/** The app as it is put together lays itself out the way its words run, not the phone's way. */
@RunWith(RobolectricTestRunner::class)
class DirectionActivityTest {
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private lateinit var activity: ActivityController<MainActivity>

  private val app
    get() = RuntimeEnvironment.getApplication() as TidalWatchApp

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    app.container.followTheFront(flowOf(Unit))
    activity = Robolectric.buildActivity(MainActivity::class.java).setup()
  }

  @After
  fun close() {
    activity.close()
    runBlocking { app.container.close() }
    Security.removeProvider("AndroidKeyStore")
  }

  private fun text(id: Int) = compose.onNode(hasText(app.getString(id)))

  private val tabs = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

  /** The tabs in the order they are composed in, once the data has been read. */
  private fun tabs(): List<SemanticsNode> {
    compose.waitUntil(TIMEOUT_MILLIS) {
      compose.onAllNodes(tabs).fetchSemanticsNodes().isNotEmpty()
    }
    return compose.onAllNodes(tabs).fetchSemanticsNodes()
  }

  /** The directions of everything in the window over the screen that [window] finds. */
  private fun directions(window: SemanticsMatcher): List<LayoutDirection> =
      compose
          .onAllNodes(hasAnyAncestor(window))
          .fetchSemanticsNodes()
          .map { it.layoutInfo.layoutDirection }
          .distinct()

  /** The screen, then a sheet, a date picker and a list, each a window of its own. */
  private fun assertLaidOut(direction: LayoutDirection) {
    val shown = tabs()
    val (home, log) = shown
    assertEquals(direction == LayoutDirection.Ltr, home.boundsInRoot.left < log.boundsInRoot.left)
    assertEquals(listOf(direction), shown.map { it.layoutInfo.layoutDirection }.distinct())

    compose.onAllNodes(tabs)[2].performClick()
    text(R.string.button_add_earlier).performScrollTo().performClick()
    assertEquals(listOf(direction), directions(isDialog()))
    text(R.string.button_cancel).performClick()

    compose.onAllNodes(tabs)[1].performClick()
    text(R.string.log_day).performClick()
    assertEquals(listOf(direction), directions(isDialog()))
    compose.onNode(hasText(app.getString(android.R.string.cancel))).performClick()

    compose.onAllNodes(tabs)[3].performClick()
    text(R.string.settings_heads_up_days).performScrollTo().performClick()
    assertEquals(listOf(direction), directions(isPopup()))
  }

  @Test
  @Config(qualifiers = "ar-rEG-ldrtl-w411dp-h2000dp")
  fun `English words on an Arabic phone are laid out left to right, sheets too`() =
      assertLaidOut(LayoutDirection.Ltr)

  @Test
  @Config(qualifiers = "ar-rXB-ldrtl-w411dp-h2000dp")
  fun `right to left words are laid out right to left, sheets too`() =
      assertLaidOut(LayoutDirection.Rtl)
}
