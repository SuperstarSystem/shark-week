package dev.alinanova.tidalwatch.di

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.SlowLogs
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.log.LogEvent
import dev.alinanova.tidalwatch.ui.log.LogSettings
import dev.alinanova.tidalwatch.ui.log.LogViewModel
import dev.alinanova.tidalwatch.ui.settings.SettingsEvent
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val TODAY = LocalDate.parse("2024-03-20")

/** A change that takes a second, so that it is still going when the next thing is asked for. */
private class SlowSettings(private val inner: SettingsRepository) : SettingsRepository by inner {
  override suspend fun update(change: (Settings) -> Settings) {
    delay(1.seconds)
    inner.update(change)
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DeletionTest {
  private val ran = mutableListOf<String>()
  private val settings = FakeSettingsRepository(Settings(tide = false))
  private val store = ViewModelStore()
  @get:Rule val folder = TemporaryFolder()
  private val marker by lazy { File(folder.root, "marker") }

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun TestScope.writes() = Writes(CoroutineScope(UnconfinedTestDispatcher(testScheduler)))

  /** On the test's own clock, the marker too. */
  private fun deletion(writes: Writes, first: List<suspend () -> Unit>) =
      Deletion(writes, first, { marker }, EmptyCoroutineContext)

  private fun step(name: String): suspend () -> Unit = { ran += name }

  private fun failing(name: String, failure: Exception): suspend () -> Unit = {
    ran += name
    throw failure
  }

  @Test
  fun `each step runs once, in order, with those added later last`() = runTest {
    val deletion = deletion(writes(), listOf(step("logs"), step("settings")))
    deletion.add(step("key"))
    deletion.add(step("lock"))

    assertTrue(deletion.run())

    assertEquals(listOf("logs", "settings", "key", "lock"), ran)
  }

  @Test
  fun `a step that fails does not stop the others, and the answer is false`() = runTest {
    val first = failing("logs", IOException("disk"))
    val deletion = deletion(writes(), listOf(first, step("settings")))
    deletion.add(failing("key", IllegalStateException("keystore")))
    // A step that gives up waiting is a failed step too.
    deletion.add { withTimeout(1.seconds) { delay(2.seconds) } }
    deletion.add(step("tips"))

    assertFalse(deletion.run())

    assertEquals(listOf("logs", "settings", "key", "tips"), ran)
  }

  @Test
  fun `a later step failing is also a failure, and a retry can work`() = runTest {
    var broken = true
    val deletion = deletion(writes(), listOf(step("logs")))
    deletion.add { if (broken) throw IOException("disk") }

    assertFalse(deletion.run())
    broken = false
    assertTrue(deletion.run())
  }

  @Test
  fun `the last step runs after every other one, while the mark is still there`() = runTest {
    var marked = false
    val deletion =
        Deletion(writes(), listOf(step("logs")), { marker }, EmptyCoroutineContext) {
          marked = marker.exists()
          ran += "lock"
        }
    deletion.add(step("key"))

    assertTrue(deletion.run())

    assertEquals(listOf("logs", "key", "lock"), ran)
    assertTrue(marked)
    assertFalse(marker.exists())
  }

  @Test
  fun `the last step does not run when any other step failed`() = runTest {
    val first = failing("logs", IOException("disk"))
    val deletion =
        Deletion(writes(), listOf(first, step("settings")), { marker }, EmptyCoroutineContext) {
          ran += "lock"
        }

    assertFalse(deletion.run())

    assertEquals(listOf("logs", "settings"), ran)
    assertFalse(marker.exists())
  }

  @Test
  fun `a last step that fails makes the answer false`() = runTest {
    val last = failing("lock", IOException("disk"))
    val deletion = Deletion(writes(), listOf(step("logs")), { marker }, EmptyCoroutineContext, last)

    assertFalse(deletion.run())

    assertEquals(listOf("logs", "lock"), ran)
    assertFalse(marker.exists())
  }

  @Test
  fun `finishing a delete that was cut short runs the last step the same way`() = runTest {
    var broken = true
    val deletion =
        Deletion(
            writes(),
            listOf({ if (broken) throw IOException("disk") }),
            { marker },
            EmptyCoroutineContext,
            step("lock"),
        )

    marker.createNewFile()
    assertFalse(deletion.finishCutShort())
    assertEquals(emptyList<String>(), ran)

    broken = false
    marker.createNewFile()
    assertTrue(deletion.finishCutShort())
    assertEquals(listOf("lock"), ran)
  }

  @Test
  fun `a caller that is cancelled does not cut the delete short`() = runTest {
    val deletion = deletion(writes(), listOf({ delay(1.seconds) }, step("settings")))
    val caller = launch { deletion.run() }
    runCurrent()

    caller.cancel()
    advanceUntilIdle()

    assertEquals(listOf("settings"), ran)
  }

  @Test
  fun `the marker is there while the steps run, and gone after them, failed or not`() = runTest {
    val seen = mutableListOf<Boolean>()
    val deletion = deletion(writes(), listOf({ seen += marker.exists() }))
    deletion.add { throw IOException("disk") }

    assertFalse(deletion.run())

    assertEquals(listOf(true), seen)
    assertFalse(marker.exists())
  }

  @Test
  fun `a marker that cannot be written does not stop the delete`() = runTest {
    val nowhere = File(folder.root, "no such folder/marker")
    val deletion = Deletion(writes(), listOf(step("logs")), { nowhere }, EmptyCoroutineContext)

    assertTrue(deletion.run())

    assertEquals(listOf("logs"), ran)
  }

  @Test
  fun `a marker that cannot be removed is a failure`() = runTest {
    // A folder with something in it cannot be removed as a file.
    File(marker, "stuck").apply { parentFile!!.mkdirs() }.createNewFile()
    val deletion = deletion(writes(), listOf(step("logs")))

    assertFalse(deletion.run())

    assertEquals(listOf("logs"), ran)
  }

  @Test
  fun `with no marker, finishing deletes nothing`() = runTest {
    assertTrue(deletion(writes(), listOf(step("logs"))).finishCutShort())

    assertEquals(emptyList<String>(), ran)
  }

  @Test
  fun `with a marker, finishing runs every step and removes it`() = runTest {
    marker.createNewFile()
    val deletion = deletion(writes(), listOf(step("logs")))
    deletion.add(step("key"))

    assertTrue(deletion.finishCutShort())

    assertEquals(listOf("logs", "key"), ran)
    assertFalse(marker.exists())
  }

  // With the screens' own view models

  private inline fun <reified T : ViewModel> made(crossinline make: () -> T): T =
      ViewModelProvider.create(store, viewModelFactory { initializer { make() } })[T::class]

  private fun TestScope.logModel(logs: LogRepository, writes: Writes): LogViewModel {
    val model = made {
      LogViewModel(
          logs,
          LogSettings(settings) { null },
          flowOf(TODAY),
          writes,
          Splashes(),
          SavedStateHandle(),
      )
    }
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
    return model
  }

  private fun deletionOf(writes: Writes, logs: LogRepository) =
      deletion(writes, listOf(logs::deleteEverything, settings::reset))

  @Test
  fun `a note and a tap still being saved do not come back`() = runTest {
    val inner = FakeLogRepository()
    val logs = SlowLogs(inner)
    val writes = writes()
    val model = logModel(logs, writes)
    model.onEvent(LogEvent.FlowTapped(TODAY, FlowLevel.LIGHT))
    model.onEvent(LogEvent.NoteTyped(TODAY, "heliotrope"))
    // As the screen does when the field is left, which is before Settings can be reached.
    model.onEvent(LogEvent.NoteLeft)

    val done = async { deletionOf(writes, logs).run() }
    advanceUntilIdle()

    assertTrue(done.await())
    assertEquals(History(), inner.history.first())
    assertEquals(Settings(), settings.settings.first())
    assertEquals("", model.state.value!!.note)
    assertNull(model.state.value!!.flow)
  }

  @Test
  fun `the screen that asked can go, and everything is still deleted`() = runTest {
    val inner = FakeLogRepository()
    inner.addStart(TODAY)
    val logs = SlowLogs(inner)
    val writes = writes()
    // A save ahead of the delete in the queue, so that the delete has not started yet.
    writes.write { logs.updateDay(TODAY) { null } }
    val deletion = deletionOf(writes, logs)
    val model = made {
      SettingsViewModel(settings, writes, deletion::run, "1", SavedStateHandle()) { null }
    }
    model.onEvent(SettingsEvent.DeleteTapped)
    model.onEvent(SettingsEvent.DeleteConfirmed)

    store.clear()
    advanceUntilIdle()

    assertEquals(History(), inner.history.first())
    assertEquals(Settings(), settings.settings.first())
  }

  @Test
  fun `a change on Settings made just before does not outlast the delete`() = runTest {
    val writes = writes()
    val model = made {
      SettingsViewModel(SlowSettings(settings), writes, { true }, "1", SavedStateHandle()) { null }
    }

    model.onEvent(SettingsEvent.GearAdded("heat pad"))
    // A save that went round the queue would still be going when the settings are reset.
    val done = async { deletionOf(writes, FakeLogRepository()).run() }
    advanceUntilIdle()

    assertTrue(done.await())
    assertEquals(Settings(), settings.settings.first())
  }
}
