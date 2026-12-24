package dev.alinanova.tidalwatch.di

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.remind.ReminderWorker
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import dev.alinanova.tidalwatch.tips.MARKER_KEY
import dev.alinanova.tidalwatch.tips.ModelsAnswer
import dev.alinanova.tidalwatch.tips.TipsAnswer
import dev.alinanova.tidalwatch.ui.home.HomeViewModel
import dev.alinanova.tidalwatch.ui.home.TipsCardViewModel
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsViewModel
import kotlin.reflect.KClass
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

/** The list of models is asked for after "Save key" and by the chooser, and by nothing else. */
@RunWith(RobolectricTestRunner::class)
class ModelListInAppTest {
  @get:Rule val work = TestWorkManager()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val tipsClient = HandClient()
  private val models = HandModelsClient()
  private val container =
      AppContainer(
          app,
          SoftwareSecretKeys(),
          tipsClient,
          modelsClient = models,
          pinHasher = FakePinHasher(),
          biometricGate = FakeBiometricGate(),
      )

  @Before
  fun start() {
    // The job runs in the application's container, which gives way to the test's.
    runBlocking { app.container.close() }
    app.container = container
  }

  @After fun close() = runBlocking { container.close() }

  private suspend fun until(condition: suspend () -> Boolean) =
      withTimeout(10.seconds) {
        while (!condition()) {
          // The lock works on the main thread, which this test holds.
          shadowOf(Looper.getMainLooper()).idle()
          delay(10.milliseconds)
        }
      }

  private suspend fun runTheJob() =
      assertEquals(
          ListenableWorker.Result.success(),
          TestListenableWorkerBuilder<ReminderWorker>(app).build().doWork(),
      )

  private suspend fun answerTips(count: Int) {
    until { tipsClient.asked.size == count }
    tipsClient.asked.last().answer.complete(TipsAnswer.Tips("Rest a little."))
    until { !container.tipsState.first().busy }
  }

  @Test
  fun `only saving a key and opening the chooser ask for the list`(): Unit = runBlocking {
    container.settings.update { it.copy(tipsOnOpen = true, remindersOn = true) }
    // Without a key, the chooser asks nothing either.
    container.openModelChooser()
    container.saveKey(MARKER_KEY)
    until { models.asked.size == 1 }
    models.asked
        .single()
        .answer
        .complete(ModelsAnswer.Models(listOf(ModelChoice("claude-a-1", "A"))))
    until { container.modelChoices.first().choices.size == 2 }
    // Only then can the chooser's request below start.
    until { models.asked.single().job.isCompleted }

    container.followTheFront(flowOf(Unit))
    until { container.opened.value }
    answerTips(1)
    val screens = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    fun <T : ViewModel> open(screen: KClass<T>, factory: ViewModelProvider.Factory) =
        ViewModelProvider(screens.get(), factory)[screen.java]
    open(HomeViewModel::class, container.homeFactory())
    open(SettingsViewModel::class, container.settingsFactory())
    open(TipsSettingsViewModel::class, container.tipsSettingsFactory())
    open(TipsCardViewModel::class, container.tipsCardFactory()).onGet()
    answerTips(2)
    container.modelChoices.first()
    runTheJob()

    assertEquals(1, models.asked.size)
    container.openModelChooser()
    until { models.asked.size == 2 }
    screens.pause().stop().destroy()
  }

  // What was opened before a key was saved does not count for that key.
  @Test
  fun `saving a key offline after a visit to the chooser says nothing`() = runBlocking {
    container.openModelChooser()
    container.saveKey(MARKER_KEY)
    until { models.asked.size == 1 }

    models.asked.single().answer.complete(ModelsAnswer.NotSent)

    delay(200.milliseconds)
    assertEquals(null, container.modelChoices.first().sentence)
  }

  @Test
  fun `remove key and delete everything empty the chooser`() = runBlocking {
    for (empty in
        listOf<suspend () -> Unit>(
            { container.removeKey() },
            { container.deleteEverything() },
        )) {
      val before = models.asked.size
      container.saveKey(MARKER_KEY)
      until { models.asked.size > before }
      models.asked
          .last()
          .answer
          .complete(ModelsAnswer.Models(listOf(ModelChoice("claude-a-1", "A"))))
      until { container.modelChoices.first().choices.size == 2 }

      empty()

      until { container.modelChoices.first().choices.size == 1 }
    }
  }
}
