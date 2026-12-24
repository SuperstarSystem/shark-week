package dev.alinanova.tidalwatch

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.alinanova.tidalwatch.backup.FakeDocumentsProvider
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.di.saveBackup
import dev.alinanova.tidalwatch.remind.TestWorkManager
import java.security.Security
import java.time.LocalDate
import kotlinx.coroutines.flow.first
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

private const val TIMEOUT_MILLIS = 10_000L

private val SAVED = History(sharkWeeks = listOf(SharkWeek(LocalDate.of(2024, 2, 12), null)))

/** Android's file screens as the activity opens them, and what comes back from them. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class BackupActivityTest {
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val container
    get() = app.container

  private lateinit var provider: FakeDocumentsProvider
  private lateinit var activity: ActivityController<MainActivity>

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    provider = FakeDocumentsProvider.install()
    container.followTheFront(flowOf(Unit))
    activity = Robolectric.buildActivity(MainActivity::class.java).setup()
  }

  @After
  fun close() {
    activity.close()
    runBlocking { container.close() }
    Security.removeProvider("AndroidKeyStore")
  }

  private fun openTab(name: String) {
    compose.waitUntil(TIMEOUT_MILLIS) {
      compose.onAllNodes(hasText(name)).fetchSemanticsNodes().isNotEmpty()
    }
    compose
        .onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        .performClick()
  }

  private fun history(): History = runBlocking { container.logs.history.first() }

  private fun tap(words: String) = compose.onNodeWithText(words).performScrollTo().performClick()

  private fun waitFor(words: String) =
      compose.waitUntil(TIMEOUT_MILLIS) {
        compose.onAllNodes(hasText(words, substring = true)).fetchSemanticsNodes().isNotEmpty()
      }

  /** The file screen that was opened last. */
  private fun fileScreen() = shadowOf(activity.get()).nextStartedActivityForResult

  private fun answer(requestCode: Int, document: Uri?) {
    val result = if (document == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
    activity
        .get()
        .activityResultRegistry
        .dispatchResult(
            requestCode,
            result,
            Intent().setData(document),
        )
    compose.waitForIdle()
  }

  private fun savedDocument(): Uri {
    val document = provider.put("backup.json")
    runBlocking {
      container.logs.replaceAll(SAVED)
      check(container.saveBackup(document))
      container.logs.deleteEverything()
    }
    return document
  }

  @Test
  fun `Save a backup asks for a new JSON file with the day in its name, and fills it`() {
    openTab("Settings")

    tap("Save a backup")
    val screen = fileScreen()
    val document = provider.put("new.json")
    answer(screen.requestCode, document)

    assertEquals(Intent.ACTION_CREATE_DOCUMENT, screen.intent.action)
    assertEquals("application/json", screen.intent.type)
    assertEquals(
        "tidal-watch-backup-${LocalDate.now()}.json",
        screen.intent.getStringExtra(Intent.EXTRA_TITLE),
    )
    waitFor("Backup saved.")
  }

  @Test
  fun `Load a backup offers JSON and any file, and loads after the question`() {
    val document = savedDocument()
    openTab("Settings")

    tap("Load a backup")
    val screen = fileScreen()
    answer(screen.requestCode, document)

    assertEquals(Intent.ACTION_OPEN_DOCUMENT, screen.intent.action)
    assertEquals(
        listOf("application/json", "*/*"),
        screen.intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList(),
    )
    waitFor("Load this backup?")
    assertEquals(History(), history())
    compose.onNodeWithText("Load it").performClick()
    waitFor("Backup loaded.")
    assertEquals(SAVED, history())
  }

  @Test
  fun `a file screen closed with no file changes nothing`() {
    openTab("Settings")

    tap("Load a backup")
    answer(fileScreen().requestCode, null)
    tap("Save a backup")
    answer(fileScreen().requestCode, null)

    compose.onNodeWithText("That file did not work").assertDoesNotExist()
    compose.onNodeWithText("That backup could not be saved.").assertDoesNotExist()
  }

  @Test
  fun `Choose folder opens the folder screen, and the answer is taken`() {
    openTab("Settings")

    tap("Choose folder")
    val screen = fileScreen()
    answer(screen.requestCode, provider.tree)

    assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, screen.intent.action)
    waitFor("No backup yet.")
  }

  @Test
  fun `with no app for the file screens, it says so and does not crash`() {
    openTab("Settings")
    shadowOf(app).checkActivities(true)

    tap("Save a backup")
    waitFor("That backup could not be saved.")
    tap("Load a backup")
    waitFor("It could not be opened.")
    compose.onNodeWithText("OK").performClick()
    tap("Choose folder")
    waitFor("That folder cannot be used.")
  }

  @Test
  fun `the answer reaches an activity made anew after the process was ended`() {
    val document = savedDocument()
    openTab("Settings")
    tap("Load a backup")
    val requestCode = fileScreen().requestCode

    val kept = Bundle()
    activity.saveInstanceState(kept).pause().stop().destroy()
    activity = Robolectric.buildActivity(MainActivity::class.java).create(kept).start().resume()
    activity.visible()
    answer(requestCode, document)

    waitFor("Load this backup?")
    compose.onNodeWithText("Load it").performClick()
    waitFor("Backup loaded.")
    assertEquals(SAVED, history())
  }

  @Test
  fun `a note typed just before a load does not come back over it`() {
    val document = savedDocument()
    openTab("Log")
    compose.onNode(hasSetTextAction() and hasText("Note")).performTextInput("heliotrope")

    openTab("Settings")
    tap("Load a backup")
    answer(fileScreen().requestCode, document)
    waitFor("Load this backup?")
    compose.onNodeWithText("Load it").performClick()
    waitFor("Backup loaded.")

    openTab("Log")
    compose.onNode(hasText("heliotrope", substring = true)).assertDoesNotExist()
    assertEquals(SAVED, history())
  }
}
