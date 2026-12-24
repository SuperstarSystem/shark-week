package dev.alinanova.tidalwatch.ui.log

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.ui.common.FailingLogs
import dev.alinanova.tidalwatch.ui.common.Failure
import dev.alinanova.tidalwatch.ui.common.Failures
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.words.builtInSymptom
import java.io.IOException
import java.time.LocalDate
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val TODAY = LocalDate.parse("2024-03-20")
private val YESTERDAY = TODAY.minusDays(1)

/** When a note cannot be saved: what stays in its field, and when it is said at the bottom. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NoteSavingTest {
  private val splashes = Splashes(TestTimeSource())
  private val failures = Failures()
  private val settings = FakeSettingsRepository()
  private val store = ViewModelStore()

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun TestScope.unwatched(
      logs: LogRepository,
      replaced: Flow<Unit> = emptyFlow(),
      setAsides: () -> Int = { 0 },
  ): LogViewModel {
    val words = LogSettings(settings) { builtInSymptom(RuntimeEnvironment.getApplication(), it) }
    val writes =
        Writes(CoroutineScope(UnconfinedTestDispatcher(testScheduler)), failures, setAsides)
    val factory = viewModelFactory {
      initializer {
        LogViewModel(logs, words, flowOf(TODAY), writes, splashes, SavedStateHandle(), replaced)
      }
    }
    return ViewModelProvider.create(store, factory)[LogViewModel::class]
  }

  /** A view model whose state is watched, as a screen would, for the length of the test. */
  private fun TestScope.model(
      logs: LogRepository,
      replaced: Flow<Unit> = emptyFlow(),
  ): LogViewModel {
    val model = unwatched(logs, replaced)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
    return model
  }

  private val LogViewModel.now
    get() = state.value!!

  private suspend fun LogRepository.log() = history.first().logs[TODAY]

  private fun LogViewModel.type(text: String, day: LocalDate = TODAY) =
      onEvent(LogEvent.NoteTyped(day, text))

  @Test
  fun `a note that cannot be saved stays as typed and is marked, until a save works`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    model.noteOnScreen(TODAY)
    logs.failSaves = true

    model.type("heliotrope")
    model.onEvent(LogEvent.NoteLeft)

    assertEquals("heliotrope", model.now.note)
    assertTrue(model.now.noteUnkept)
    // It is said under the note, not a second time at the bottom.
    assertNull(failures.waiting.value)

    logs.failSaves = false
    model.type("heliotrope and more")
    assertTrue(model.now.noteUnkept)
    model.onEvent(LogEvent.NoteLeft)

    assertEquals("heliotrope and more", model.now.note)
    assertFalse(model.now.noteUnkept)
  }

  @Test
  fun `the mark is the day's own, and the unkept text stays with it`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failSaves = true
    model.type("heliotrope")
    model.onEvent(LogEvent.NoteLeft)

    model.onEvent(LogEvent.DayPicked(YESTERDAY))
    assertFalse(model.now.noteUnkept)

    model.onEvent(LogEvent.DayPicked(TODAY))
    assertEquals("heliotrope", model.now.note)
    assertTrue(model.now.noteUnkept)

    // Typing on another day lets the unkept text go: what is stored is shown, with no mark.
    logs.failSaves = false
    model.type("teal", YESTERDAY)
    model.onEvent(LogEvent.NoteLeft)
    assertEquals("", model.now.note)
    assertFalse(model.now.noteUnkept)
  }

  @Test
  fun `a note that fails with Log left is said at the bottom, and is there on coming back`() =
      runTest {
        val logs = FailingLogs()
        val model = model(logs)
        model.noteOnScreen(TODAY)
        logs.failSaves = true
        model.type("heliotrope")

        // As the field does when it goes.
        model.noteOnScreen(null)
        model.onEvent(LogEvent.NoteLeft)

        assertEquals(Failure.SAVE, failures.waiting.value)
        assertEquals("heliotrope", model.now.note)
        assertTrue(model.now.noteUnkept)
      }

  @Test
  fun `a note that fails while the field shows another day is said at the bottom`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failSaves = true
    model.type("heliotrope")

    model.noteOnScreen(YESTERDAY)
    model.onEvent(LogEvent.NoteLeft)

    assertEquals(Failure.SAVE, failures.waiting.value)
  }

  /** Types on with saves failing, and waits for the next of them. */
  private fun TestScope.tryToSave(model: LogViewModel, text: String, day: LocalDate = TODAY) {
    model.type(text, day)
    advanceTimeBy(301)
  }

  @Test
  fun `a note that keeps failing out of sight is said once, not at every try`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failSaves = true

    tryToSave(model, "helio")
    assertEquals(Failure.SAVE, failures.waiting.value)
    failures.said(Failure.SAVE)
    tryToSave(model, "heliotr")
    tryToSave(model, "heliotrope")

    assertNull(failures.waiting.value)
  }

  @Test
  fun `a note that fails again after a save has worked is said again`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failSaves = true
    tryToSave(model, "helio")
    failures.said(Failure.SAVE)

    logs.failSaves = false
    tryToSave(model, "heliotr")
    logs.failSaves = true
    tryToSave(model, "heliotrope")

    assertEquals(Failure.SAVE, failures.waiting.value)
  }

  @Test
  fun `a failure seen under the note is said at the bottom once the line is out of sight`() =
      runTest {
        val logs = FailingLogs()
        val model = model(logs)
        model.noteOnScreen(TODAY)
        logs.failSaves = true
        tryToSave(model, "helio")
        assertNull(failures.waiting.value)

        // The keyboard comes over the line.
        model.noteOnScreen(null)
        tryToSave(model, "heliotr")
        assertEquals(Failure.SAVE, failures.waiting.value)
        failures.said(Failure.SAVE)
        model.noteOnScreen(TODAY)
        tryToSave(model, "heliotro")
        model.noteOnScreen(null)
        tryToSave(model, "heliotrope")

        assertNull(failures.waiting.value)
      }

  @Test
  fun `another day, or everything deleted, starts a new run of failures`() = runTest {
    val logs = FailingLogs()
    val replaced = MutableSharedFlow<Unit>()
    val model = model(logs, replaced = replaced)
    logs.failSaves = true
    tryToSave(model, "helio")
    failures.said(Failure.SAVE)

    model.onEvent(LogEvent.DayPicked(YESTERDAY))
    model.onEvent(LogEvent.DayPicked(TODAY))
    tryToSave(model, "heliotr")
    assertEquals(Failure.SAVE, failures.waiting.value)
    failures.said(Failure.SAVE)

    replaced.emit(Unit)
    tryToSave(model, "heliotrope")
    assertEquals(Failure.SAVE, failures.waiting.value)
  }

  @Test
  fun `a failure dropped while the app is away does not count as said`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failSaves = true
    failures.wentAway()
    tryToSave(model, "helio")
    assertNull(failures.waiting.value)

    failures.cameBack()
    tryToSave(model, "heliotr")
    assertEquals(Failure.SAVE, failures.waiting.value)
    failures.said(Failure.SAVE)
    tryToSave(model, "heliotrope")

    assertNull(failures.waiting.value)
  }

  @Test
  fun `a failure wiped as the app is left is said again on coming back, once`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failSaves = true
    tryToSave(model, "helio")
    assertEquals(Failure.SAVE, failures.waiting.value)

    // Left before the snackbar had shown it.
    failures.wentAway()
    failures.cameBack()
    tryToSave(model, "heliotr")
    assertEquals(Failure.SAVE, failures.waiting.value)
    failures.said(Failure.SAVE)
    tryToSave(model, "heliotrope")

    assertNull(failures.waiting.value)
  }

  @Test
  fun `a note that fails as the view model goes is still said`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    model.noteOnScreen(TODAY)
    logs.failSaves = true
    model.type("heliotrope")

    store.clear()

    assertEquals(Failure.SAVE, failures.waiting.value)
  }

  @Test
  fun `a note that met a damaged database off the screen is not said here`() = runTest {
    var setAsides = 0
    val logs =
        object : LogRepository by FakeLogRepository() {
          override suspend fun updateDay(date: LocalDate, change: (DayLog?) -> DayLog?) {
            setAsides++
            throw IOException("made up")
          }
        }
    val model = unwatched(logs, setAsides = { setAsides })
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
    model.type("heliotrope")

    model.onEvent(LogEvent.NoteLeft)

    // Home says what happened to the database; the text stays in its field.
    assertNull(failures.waiting.value)
    assertTrue(model.now.noteUnkept)
  }
}
