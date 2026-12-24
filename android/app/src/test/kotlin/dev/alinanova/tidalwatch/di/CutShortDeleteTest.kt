package dev.alinanova.tidalwatch.di

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.data.DataStoreSettingsRepository
import dev.alinanova.tidalwatch.data.RoomLogRepository
import dev.alinanova.tidalwatch.data.appDatabase
import dev.alinanova.tidalwatch.data.settingsStore
import dev.alinanova.tidalwatch.keys.EncryptedApiKeyStore
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.KeptTips
import dev.alinanova.tidalwatch.tips.Tips
import dev.alinanova.tidalwatch.tips.TipsStore
import dev.alinanova.tidalwatch.tips.TipsStores
import dev.alinanova.tidalwatch.ui.common.Writes
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val DAY = LocalDate.parse("2024-03-20")

/** The logs, the settings, and the key with the tips. */
private const val STEPS = 3

/** A delete that the process dies in, over the real files. */
@RunWith(RobolectricTestRunner::class)
class CutShortDeleteTest {
  private val app = RuntimeEnvironment.getApplication()
  private val marker = File(app.noBackupFilesDir, DELETION_MARKER_NAME)

  /** The Keystore outlasts the process. */
  private val secretKeys = SoftwareSecretKeys()

  /** What one process has of the app, with the steps that the container registers. */
  private inner class Run {
    val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val database = appDatabase(app)
    val logs = RoomLogRepository(database)
    private val settings = DataStoreSettingsRepository(settingsStore(app, scope))
    private val keys = EncryptedApiKeyStore(app, secretKeys, Dispatchers.IO)
    private val tipsStore = TipsStore(app, scope)
    val writes = Writes(scope)
    private val tips =
        Tips(
            HandClient(),
            TipsStores(keys, keys, tipsStore, logs, settings),
            flowOf(DAY),
            writes,
            scope,
        )
    val steps: List<suspend () -> Unit> =
        listOf(logs::deleteEverything, settings::reset, tips::delete)

    suspend fun fill() {
      logs.addStart(DAY)
      settings.update { it.copy(tide = false) }
      keys.save("not-a-real-key")
      tipsStore.keep(DAY, "Rest a little.")
      tipsStore.markOpened(DAY)
    }

    suspend fun assertEmpty() {
      assertEquals(History(), logs.history.first())
      assertEquals(Settings(), settings.settings.first())
      assertNull(keys.read())
      assertNull(secretKeys.get())
      val kept = tipsStore.kept.first()
      assertEquals(KeptTips(rewrite = kept.rewrite), kept)
    }

    suspend fun end() {
      scope.coroutineContext.job.cancelAndJoin()
      database.close()
    }
  }

  private fun deletion(run: Run, steps: List<suspend () -> Unit>) =
      Deletion(run.writes, steps, { marker })

  /** Starts a delete whose process dies after [done] steps. */
  private suspend fun Run.dieAfter(done: Int) {
    val death: suspend () -> Unit = {
      scope.cancel()
      currentCoroutineContext().ensureActive()
    }
    val dying = deletion(this, steps.take(done) + death + steps.drop(done))
    // It never hears back, as the queue is gone.
    val caller = CoroutineScope(Dispatchers.IO).launch { dying.run() }
    scope.coroutineContext.job.join()
    caller.cancelAndJoin()
    end()
  }

  /** The next start, up to the moment screens may show. */
  private suspend fun nextStart(): Run {
    val run = Run()
    val deletion = deletion(run, run.steps)
    val opening = Opening(run.scope, { deletion.finishCutShort() }, onOpened = {})
    assertFalse(opening.opened.value)
    opening.follow(flowOf(Unit))
    assertTrue(opening.opened.value)
    return run
  }

  @Test
  fun `dying after any step, the delete is finished by the next start`() = runBlocking {
    for (done in 0..STEPS) {
      val first = Run()
      assertEquals(STEPS, first.steps.size)
      first.fill()
      first.dieAfter(done)
      assertTrue("died after $done", marker.exists())

      val second = nextStart()

      second.assertEmpty()
      assertFalse(marker.exists())
      second.end()
    }
  }

  @Test
  fun `after a step that merely failed, what is logged next survives a restart`() = runBlocking {
    val first = Run()
    first.fill()
    val failing: suspend () -> Unit = { throw IOException("made up") }
    assertFalse(deletion(first, first.steps + failing).run())
    assertFalse(marker.exists())
    first.logs.addStart(DAY)
    first.end()

    val second = nextStart()

    assertEquals(setOf(DAY), second.logs.history.first().starts.toSet())
    second.end()
  }
}
