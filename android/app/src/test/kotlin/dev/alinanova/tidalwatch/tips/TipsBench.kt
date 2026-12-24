package dev.alinanova.tidalwatch.tips

import android.content.Context
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.FakeApiKeyStore
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.ui.common.Failures
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.common.tellingUnread
import java.io.IOException
import java.time.LocalDate
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.robolectric.RuntimeEnvironment

/** Made up, and marked so that a test can look for it. */
internal const val MARKER_KEY = "not-a-real-key-MARKER-51d0e2"

internal val TODAY: LocalDate = LocalDate.parse("2025-06-15")

/** Settings that can be made to fail on reading. */
internal class BreakableSettings(private val inner: FakeSettingsRepository) :
    SettingsRepository by inner {
  var broken = false

  /** How often the settings were read, counting the reads that failed. */
  var reads = 0
    private set

  override val settings = flow {
    reads++
    if (broken) throw IOException("made up")
    emit(inner.settings.first())
  }
}

/** The use case over fakes and a real [TipsStore], all run by the test's own clock. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class TipsBench(private val test: TestScope) {
  val context: Context = RuntimeEnvironment.getApplication()
  val scope = CoroutineScope(StandardTestDispatcher(test.testScheduler) + SupervisorJob())
  val keys = FakeApiKeyStore()
  val logs = FakeLogRepository()
  val settings = BreakableSettings(FakeSettingsRepository())
  val store = TipsStore(context, scope)
  val day = MutableStateFlow(TODAY)
  val client = HandClient()
  val failures = Failures()
  val writes = Writes(scope, failures)
  private val stores = TipsStores(keys, keys, store, logs, settings)
  val tips = Tips(client, stores, day, writes, scope)
  val modelsClient = HandModelsClient()
  val list =
      ModelList(modelsClient, stores, settings.tellingUnread(failures, writes.done), writes, scope)

  /** Runs everything that can run until only answers are waited for. */
  fun settle() = test.advanceUntilIdle()

  /** Lets [by] of the test's time pass, for what would be done again and again. */
  fun pass(by: Duration) = test.testScheduler.advanceTimeBy(by)

  suspend fun withKey(tipsOnOpen: Boolean = false): TipsBench {
    keys.save(MARKER_KEY)
    settings.update { Settings(tipsOnOpen = tipsOnOpen) }
    return this
  }

  fun get() {
    tips.get()
    settle()
  }

  fun open() {
    tips.onOpened()
    settle()
  }

  fun answer(answer: TipsAnswer) {
    client.asked.last().answer.complete(answer)
    settle()
  }

  fun reply(text: String) = answer(TipsAnswer.Tips(text))

  /** "Delete everything", as `Deletion` runs it: inside the queue. */
  suspend fun deleteEverything() {
    writes.await { tips.delete() }
    settle()
  }

  suspend fun state(): TipsState {
    settle()
    return tips.state.first()
  }

  suspend fun kept(): KeptTips = store.kept.first()

  suspend fun close() = scope.coroutineContext.job.cancelAndJoin()
}

/** Runs [block] with a bench of its own, and frees the tips file afterwards. */
internal fun bench(block: suspend TipsBench.() -> Unit) = runTest {
  val bench = TipsBench(this)
  try {
    bench.block()
  } finally {
    bench.close()
  }
}
