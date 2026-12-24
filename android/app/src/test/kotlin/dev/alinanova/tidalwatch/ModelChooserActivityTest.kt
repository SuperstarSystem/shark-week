package dev.alinanova.tidalwatch

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import dev.alinanova.tidalwatch.tips.MARKER_KEY
import dev.alinanova.tidalwatch.tips.ModelsAnswer
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
private const val NOT_LOADED = "The list of models could not be loaded."
private const val WRONG_KEY = "That key is not working."

/** The key and the model chooser on the real Settings screen, with the list given by hand. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class ModelChooserActivityTest {
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val models = HandModelsClient()
  private val container =
      AppContainer(app, SoftwareSecretKeys(), HandClient(), modelsClient = models)
  private lateinit var activity: ActivityController<MainActivity>

  @Before
  fun start() {
    runBlocking { app.container.close() }
    app.container = container
    container.followTheFront(flowOf(Unit))
    activity = Robolectric.buildActivity(MainActivity::class.java).setup()
    waitFor { exists("Settings") }
    compose
        .onNode(
            hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        )
        .performClick()
  }

  /** The activity goes first, as it reads the files while it is up. */
  @After
  fun close() {
    activity.close()
    runBlocking { container.close() }
  }

  private fun exists(text: String) =
      compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

  private fun waitFor(condition: () -> Boolean) = compose.waitUntil(TIMEOUT_MILLIS, condition)

  private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

  private fun saveAKey() {
    compose
        .onNode(hasSetTextAction() and hasText("Anthropic API key"))
        .performScrollTo()
        .performTextInput(MARKER_KEY)
    tap("Save key")
    waitFor { models.asked.size == 1 }
  }

  /**
   * Answers the last request and waits until it has been dealt with. Until then no other one can
   * start, and a chooser opened meanwhile counts for this one too.
   */
  private fun answer(answer: ModelsAnswer) {
    val request = models.asked.last()
    request.answer.complete(answer)
    waitFor { request.job.isCompleted }
  }

  private fun hasKey() = runBlocking { container.hasKey.first() }

  @Test
  fun `saving and opening ask once each, a refused key is said and stays, a good one fills`() {
    saveAKey()
    answer(ModelsAnswer.WrongKey)

    waitFor { exists(WRONG_KEY) }
    assertTrue(hasKey())
    assertEquals(1, models.asked.size)

    tap("Model")
    waitFor { models.asked.size == 2 }
    val list = listOf(ModelChoice("claude-opus-5-6", "Claude Opus 5.6"))
    answer(ModelsAnswer.Models(list))

    waitFor { exists("Claude Opus 5.6") && !exists(WRONG_KEY) }
    compose.onNodeWithText("Claude Opus 5.6").performClick()
    waitFor { runBlocking { container.settings.settings.first().tipsModel } == "claude-opus-5-6" }
    assertEquals(2, models.asked.size)
  }

  @Test
  fun `offline after saving shows nothing, and the chooser then says the list is missing`() {
    val seen = CopyOnWriteArrayList<ModelsSentence>()
    val watching = CoroutineScope(Dispatchers.Default)
    watching.launch { container.modelChoices.collect { it.sentence?.let(seen::add) } }
    saveAKey()
    // Not opened before the first request is over: its failure would then be told.
    answer(ModelsAnswer.NotSent)

    container.openModelChooser()
    waitFor { models.asked.size == 2 }
    assertEquals(emptyList<ModelsSentence>(), seen.toList())
    assertTrue(!exists(NOT_LOADED) && !exists(WRONG_KEY) && hasKey())

    answer(ModelsAnswer.NotSent)
    waitFor { exists(NOT_LOADED) }
    watching.cancel()
  }

  @Test
  fun `the open list says the list is missing inside itself, and turning the phone closes it`() {
    saveAKey()
    answer(ModelsAnswer.NotSent)
    tap("Model")
    waitFor { models.asked.size == 2 }
    answer(ModelsAnswer.NotSent)
    waitFor { exists(NOT_LOADED) }

    // The list covers the sentence under the field, so it is also a line in the list.
    compose.onNode(hasText(NOT_LOADED) and hasAnyAncestor(isPopup())).assertExists()

    activity.recreate()
    compose.waitForIdle()

    compose.onNode(isPopup()).assertDoesNotExist()
  }
}
