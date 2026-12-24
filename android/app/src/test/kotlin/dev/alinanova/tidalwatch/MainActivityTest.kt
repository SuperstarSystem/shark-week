package dev.alinanova.tidalwatch

import android.Manifest
import android.os.Looper
import android.provider.Settings as AndroidSettings
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.ui.common.Failure
import dev.alinanova.tidalwatch.ui.history.fullDate
import java.security.Security
import java.time.Duration
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

private const val TIMEOUT_MILLIS = 10_000L

/** The app as it is put together: what the activity does with the screens. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class MainActivityTest {
  // The app schedules its job when it comes to the front, and takes it away on a delete.
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private lateinit var activity: ActivityController<MainActivity>

  private val container
    get() = (RuntimeEnvironment.getApplication() as TidalWatchApp).container

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    // Robolectric never brings the process's own lifecycle to the front, so the test says it is.
    container.followTheFront(flowOf(Unit))
    activity = Robolectric.buildActivity(MainActivity::class.java).setup()
  }

  /** The activity goes first, as it reads both files while it is up. */
  @After
  fun close() {
    activity.close()
    runBlocking { container.close() }
    Security.removeProvider("AndroidKeyStore")
  }

  private fun tab(name: String) =
      compose.onNode(
          hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
      )

  private fun openTab(name: String) {
    // Nothing is there until the data has been read.
    compose.waitUntil(TIMEOUT_MILLIS) {
      compose.onAllNodes(hasText(name)).fetchSemanticsNodes().isNotEmpty()
    }
    tab(name).performClick()
  }

  @Test
  fun `a failure is said over the screen that is up`() {
    openTab("Log")
    // The snackbar waits for a window that is in front, which Robolectric says only when told.
    activity.windowFocusChanged(true)

    container.failures.say(Failure.SAVE)

    compose.waitUntil(TIMEOUT_MILLIS) {
      compose
          .onAllNodes(hasText("That could not be saved. Your phone may be out of space."))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  private fun history(): History = runBlocking { container.logs.history.first() }

  private fun settings(): Settings = runBlocking { container.settings.settings.first() }

  /** The day of the calendar with this date. */
  private fun calendarDay(date: LocalDate) =
      compose.onNode(hasContentDescription(fullDate(date, Locale.US), substring = true))

  @Test
  fun `coming to the front opens the app, with no key`() {
    compose.waitUntil(TIMEOUT_MILLIS) { container.opened.value }

    assertFalse(runBlocking { container.hasKey.first() })
  }

  @Test
  fun `Settings has the tips card, and Home has none without a key`() {
    openTab("Settings")
    compose.onNodeWithText("Tips from Claude (optional)").performScrollTo().assertExists()
    compose.onNodeWithText("Remove key").assertIsNotEnabled()

    tab("Home").performClick()

    compose.onNodeWithText("Get tips").assertDoesNotExist()
  }

  @Test
  fun `Settings has the reminders, and their row opens Android's notification settings`() {
    openTab("Settings")
    compose.onNodeWithText("Phone reminders").performScrollTo().assertExists()

    compose.onNodeWithText("Notification settings").performScrollTo().performClick()

    val app = RuntimeEnvironment.getApplication()
    val started = shadowOf(app).nextStartedActivity
    assertEquals(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS, started.action)
    assertEquals(app.packageName, started.getStringExtra(AndroidSettings.EXTRA_APP_PACKAGE))
    // With the permission missing, a tap on the switch asks for it, and the switch stays off.
    compose.onNodeWithText("Phone reminders").performScrollTo().performClick()
    compose.waitForIdle()
    val asked = shadowOf(activity.get()).lastRequestedPermission
    assertEquals(
        listOf(Manifest.permission.POST_NOTIFICATIONS),
        asked?.requestedPermissions?.toList(),
    )
    compose.onNodeWithText("Phone reminders").assertIsOff()
  }

  @Test
  fun `a day tapped on History opens Log on that day`() {
    val day = LocalDate.now().minusMonths(1).withDayOfMonth(15)
    openTab("History")
    compose.onNodeWithContentDescription("Previous month").performClick()

    calendarDay(day).performScrollTo().performClick()

    tab("Log").assertIsSelected()
    compose.onNodeWithText(FlowLevel.LIGHT.key).performClick()
    compose.waitUntil(TIMEOUT_MILLIS) { history().logs.isNotEmpty() }
    assertEquals(setOf(day), history().logs.keys)
  }

  @Test
  fun `History's other events reach its view model, and its sheets show`() {
    openTab("History")

    compose.onNodeWithText("Add an earlier one").performScrollTo().performClick()
    compose.onNodeWithText("Cancel").performClick()
    compose.onNodeWithText("Cancel").assertDoesNotExist()
    compose.onNodeWithContentDescription("Previous month").performClick()

    calendarDay(LocalDate.now().minusMonths(1).withDayOfMonth(1)).assertExists()
  }

  @Test
  fun `Settings' events reach its view model, and its question shows`() {
    openTab("Settings")

    compose.onNodeWithText("Ocean").performScrollTo().performClick()
    compose.waitUntil(TIMEOUT_MILLIS) { settings().theme == ThemeName.OCEAN }
    compose.onNodeWithText("Delete everything").performScrollTo().performClick()
    compose.onNodeWithText("Keep it").performClick()

    compose.onNodeWithText("Keep it").assertDoesNotExist()
    assertEquals(ThemeName.OCEAN, settings().theme)
  }

  /**
   * Log shows a note as typed until it has read the same from the logs. A person takes longer to
   * reach "Delete everything" than that takes. The test does not, and it holds the main thread
   * while it deletes, so a note not read by then would stay on the screen. A symptom saved behind
   * the note shows, once it is selected, that the screen has read both.
   */
  private fun waitUntilLogShowsWhatIsSaved() {
    runBlocking {
      container.writes
          .write {
            container.logs.updateDay(LocalDate.now()) { it?.copy(symptoms = listOf("cramps")) }
          }
          .join()
    }
    openTab("Log")
    compose.waitUntil(TIMEOUT_MILLIS) {
      compose.onAllNodes(hasText("cramps") and isSelected()).fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun `a note typed just before deleting everything does not come back`() {
    openTab("Log")
    compose.onNode(hasSetTextAction() and hasText("Note")).performTextInput("heliotrope")

    // Within the wait before a note is saved: leaving Log hands it over.
    openTab("Settings")
    compose.waitForIdle()
    waitUntilLogShowsWhatIsSaved()
    openTab("Settings")
    compose.waitForIdle()
    assertTrue(runBlocking { container.deleteEverything() })
    // Past that wait, so that a save that was still waiting would now be made.
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    compose.waitForIdle()

    tab("Settings").assertIsSelected()
    // Behind any save that is still on its way.
    runBlocking {
      val landed = CompletableDeferred<Unit>()
      container.writes.write { landed.complete(Unit) }
      landed.await()
    }
    assertEquals(History(), history())
    openTab("Log")
    compose.onNode(hasText("heliotrope", substring = true)).assertDoesNotExist()
  }
}
