package dev.alinanova.tidalwatch

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.ui.history.fullDate
import java.security.Security
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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

/** What a tap on a notification does to the app, closed or open. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class NotificationTapTest {
  // The app schedules its job when it comes to the front, and takes it away on a delete.
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private var activity: ActivityController<MainActivity>? = null

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    app.container.followTheFront(flowOf(Unit))
  }

  @After
  fun close() {
    activity?.close()
    runBlocking { app.container.close() }
    Security.removeProvider("AndroidKeyStore")
  }

  private fun launch(intent: Intent): ActivityController<MainActivity> {
    val launched = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
    activity = launched
    compose.waitUntil(TIMEOUT_MILLIS) {
      compose.onAllNodes(hasText("Home")).fetchSemanticsNodes().isNotEmpty()
    }
    return launched
  }

  private fun checkIn() = MainActivity.openLogIntent(app)

  private fun headsUp() = MainActivity.comeForwardIntent(app)

  private fun tab(name: String) =
      compose.onNode(
          hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
      )

  /** Logs a flow on the day Log shows, and says which day that was. */
  private fun dayLogShows(): LocalDate {
    compose.onNodeWithText(FlowLevel.LIGHT.key).performClick()
    fun days() = runBlocking { app.container.logs.history.first() }.logs.keys
    compose.waitUntil(TIMEOUT_MILLIS) { days().isNotEmpty() }
    return days().single()
  }

  @Test
  fun `a check-in starts the closed app on Log, on today`() {
    launch(checkIn())

    tab("Log").assertIsSelected()
    assertEquals(LocalDate.now(), dayLogShows())
  }

  @Test
  fun `a check-in opens Log on today in the open app, also after another day was shown`() {
    val launched = launch(headsUp())
    val before = launched.get()
    // Log is left on an earlier day, as it may be since the check-in came, and then another tab.
    tab("History").performClick()
    compose.onNodeWithContentDescription("Previous month").performClick()
    val earlier = LocalDate.now().minusMonths(1).withDayOfMonth(15)
    compose
        .onNode(hasContentDescription(fullDate(earlier, Locale.US), substring = true))
        .performScrollTo()
        .performClick()
    tab("Settings").performClick()

    launched.newIntent(checkIn())

    assertSame(before, launched.get())
    tab("Log").assertIsSelected()
    assertEquals(LocalDate.now(), dayLogShows())
  }

  @Test
  fun `a rotation does not open Log again`() {
    val launched = launch(checkIn())
    tab("History").performClick()

    launched.recreate()

    tab("History").assertIsSelected()
  }

  @Test
  fun `nor does a rotation after a tap on the open app`() {
    val launched = launch(headsUp())
    launched.newIntent(checkIn())
    tab("Home").performClick()

    launched.recreate()

    tab("Home").assertIsSelected()
  }

  @Test
  fun `reopened from recents, the app does not act on the old tap`() {
    launch(checkIn().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))

    tab("Home").assertIsSelected()
  }

  @Test
  fun `a heads-up starts the closed app on Home`() {
    launch(headsUp())

    tab("Home").assertIsSelected()
  }

  @Test
  fun `a heads-up leaves the open app on its tab`() {
    val launched = launch(headsUp())
    tab("Settings").performClick()

    launched.newIntent(headsUp())

    tab("Settings").assertIsSelected()
  }
}
