package dev.alinanova.tidalwatch

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
private const val SAD = "Your logs could not be read just now."

/** Logs that cannot be read until they are deleted, as with a note too big for one read. */
private class UnreadableLogs(private val inner: FakeLogRepository = FakeLogRepository()) :
    LogRepository by inner {
  val broken = MutableStateFlow(true)

  override val history: Flow<History> =
      combine(inner.history, broken) { history, fails ->
        if (fails) throw IOException("made up")
        history
      }

  override suspend fun read(): History {
    if (broken.value) throw IOException("made up")
    return inner.read()
  }

  override suspend fun deleteEverything() {
    inner.deleteEverything()
    broken.value = false
  }
}

/** The app when its logs cannot be read: the tabs are there, and Settings can be reached. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class UnreadLogsActivityTest {
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val logs = UnreadableLogs()
  private val container =
      AppContainer(
          app,
          SoftwareSecretKeys(),
          HandClient(),
          modelsClient = HandModelsClient(),
          pinHasher = FakePinHasher(),
          biometricGate = FakeBiometricGate(),
          logsInstead = logs,
      )
  private lateinit var activity: ActivityController<MainActivity>

  @Before
  fun start() {
    runBlocking { app.container.close() }
    app.container = container
    container.followTheFront(flowOf(Unit))
    activity = Robolectric.buildActivity(MainActivity::class.java).setup()
  }

  @After
  fun close() {
    activity.close()
    runBlocking { container.close() }
  }

  private fun tab(name: String) =
      compose.onNode(
          hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
      )

  private fun waitFor(text: String) =
      compose.waitUntil(TIMEOUT_MILLIS) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
      }

  @Test
  fun `the tabs stay, and each screen of the logs says why it is empty`() {
    waitFor("Settings")

    for (name in listOf("Home", "Log", "History")) {
      tab(name).performClick()
      waitFor(SAD)
    }
    // Nothing was ever shown, so the sentence is in place of the content and not also a snackbar.
    assertNull(container.failures.waiting.value)
    tab("Home").performClick()
    waitFor(SAD)
    compose.onAllNodesWithText(SAD).assertCountEquals(1)
    tab("Settings").performClick()
    compose.onNodeWithText("Delete everything").performScrollTo().assertExists()
  }

  @Test
  fun `deleting everything lets the logs be read, and the screens come back`() {
    waitFor("Settings")
    tab("Log").performClick()
    waitFor(SAD)

    assertTrue(runBlocking { container.deleteEverything() })

    compose.waitUntil(TIMEOUT_MILLIS) {
      compose.onAllNodes(hasText(SAD)).fetchSemanticsNodes().isEmpty()
    }
    assertEquals(false, runBlocking { container.failures.unread.first() })
    // The screen of the tab that was open is there, with no restart.
    waitFor("Saved on this phone as you go.")
  }
}
