package dev.alinanova.tidalwatch.ui.log

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.data.RoomLogRepository
import dev.alinanova.tidalwatch.data.withDatabase
import dev.alinanova.tidalwatch.ui.common.FailingLogs
import dev.alinanova.tidalwatch.ui.common.Failure
import dev.alinanova.tidalwatch.ui.common.Failures
import dev.alinanova.tidalwatch.ui.common.SlowLogs
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.words.builtInSymptom
import java.io.IOException
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
private val TOMORROW = TODAY.plusDays(1)

private fun dayLog(
    date: LocalDate,
    flow: FlowLevel? = null,
    symptoms: List<String> = emptyList(),
    note: String = "",
) = DayLog(date, flow, symptoms, note)

private fun historyOf(vararg logs: DayLog) = History(logs = logs.associateBy { it.date })

/** Counts the saves of days. */
private class CountingLogs(private val inner: LogRepository) : LogRepository by inner {
  val notes = mutableListOf<String>()

  override suspend fun updateDay(date: LocalDate, change: (DayLog?) -> DayLog?) {
    inner.updateDay(date, change)
    notes += inner.history.first().logs[date]?.note.orEmpty()
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LogViewModelTest {
  private val time = TestTimeSource()
  private val splashes = Splashes(time)
  private val failures = Failures()
  private val today = MutableStateFlow(TODAY)
  private val settings = FakeSettingsRepository()
  private val store = ViewModelStore()

  private fun words() =
      LogSettings(settings) { builtInSymptom(RuntimeEnvironment.getApplication(), it) }

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun TestScope.unwatched(
      logs: LogRepository,
      saved: SavedStateHandle = SavedStateHandle(),
      days: Flow<LocalDate> = today,
      replaced: Flow<Unit> = emptyFlow(),
      setAsides: () -> Int = { 0 },
  ): LogViewModel {
    val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
    val writes = Writes(scope, failures, setAsides)
    val factory = viewModelFactory {
      initializer { LogViewModel(logs, words(), days, writes, splashes, saved, replaced) }
    }
    return ViewModelProvider.create(store, factory)[LogViewModel::class]
  }

  /** A view model whose state is watched, as a screen would, for the length of the test. */
  private fun TestScope.model(
      logs: LogRepository = FakeLogRepository(),
      saved: SavedStateHandle = SavedStateHandle(),
      replaced: Flow<Unit> = emptyFlow(),
  ): LogViewModel {
    val model = unwatched(logs, saved, replaced = replaced)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
    return model
  }

  private val LogViewModel.now
    get() = state.value!!

  private suspend fun LogRepository.log(day: LocalDate = TODAY) = history.first().logs[day]

  private fun LogViewModel.flow(level: FlowLevel, day: LocalDate = TODAY) =
      onEvent(LogEvent.FlowTapped(day, level))

  private fun LogViewModel.symptom(name: String, day: LocalDate = TODAY) =
      onEvent(LogEvent.SymptomTapped(day, name))

  private fun LogViewModel.add(text: String, day: LocalDate = TODAY) =
      onEvent(LogEvent.SymptomAdded(day, text))

  private fun LogViewModel.type(text: String, day: LocalDate = TODAY) =
      onEvent(LogEvent.NoteTyped(day, text))

  // Loading and the day

  @Test
  fun `an empty day shows the built-in symptoms and then the user's own`() = runTest {
    settings.update { it.copy(customSymptoms = listOf("sore knees")) }

    val state = model().now

    assertEquals(TODAY, state.day)
    assertEquals(TODAY, state.today)
    assertNull(state.flow)
    assertEquals(DEFAULT_SYMPTOMS + "sore knees", state.symptoms)
    assertEquals(emptySet<String>(), state.selected)
    assertEquals("", state.note)
    assertNull(state.question)
  }

  @Test
  fun `the day follows today until an earlier one is picked`() = runTest {
    val saved = SavedStateHandle()
    val model = model(saved = saved)

    today.value = TOMORROW
    assertEquals(TOMORROW, model.now.day)

    model.onEvent(LogEvent.DayPicked(YESTERDAY))
    assertEquals(YESTERDAY, model.now.day)
    today.value = TOMORROW.plusDays(1)
    assertEquals(YESTERDAY, model.now.day)
  }

  @Test
  fun `picking today, or a later day, goes back to following today`() = runTest {
    val saved = SavedStateHandle()
    val model = model(saved = saved)

    for (picked in listOf(TODAY, TOMORROW)) {
      model.onEvent(LogEvent.DayPicked(YESTERDAY))
      model.onEvent(LogEvent.DayPicked(picked))

      assertEquals(TODAY, model.now.day)
      assertNull(saved.get<String>("log.day"))
    }
    today.value = TOMORROW
    assertEquals(TOMORROW, model.now.day)
  }

  @Test
  fun `today shown before the date has arrived is not kept as a picked day`() = runTest {
    val saved = SavedStateHandle()
    val model = unwatched(FakeLogRepository(), saved)

    model.show(TODAY)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }

    assertNull(saved.get<String>("log.day"))
    today.value = TOMORROW
    assertEquals(TOMORROW, model.now.day)
  }

  @Test
  fun `after the process ends, today moves on and a picked day stays`() = runTest {
    val first = SavedStateHandle()
    model(saved = first).show(TODAY)
    val second = SavedStateHandle()
    store.clear()
    model(saved = second).show(YESTERDAY)
    store.clear()
    today.value = TOMORROW

    val followed = model(saved = SavedStateHandle(mapOf("log.day" to first["log.day"])))
    assertEquals(TOMORROW, followed.now.day)
    store.clear()
    val picked = model(saved = SavedStateHandle(mapOf("log.day" to second["log.day"])))
    assertEquals(YESTERDAY, picked.now.day)
  }

  @Test
  fun `a tap lands on the day it was made on`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    today.value = TOMORROW
    model.flow(FlowLevel.LIGHT, TODAY)
    model.symptom("cramps", TODAY)
    model.add("sore knees", TODAY)
    model.type("late", TODAY)
    model.onEvent(LogEvent.NoteLeft)

    assertEquals(
        dayLog(TODAY, FlowLevel.LIGHT, listOf("cramps", "sore knees"), "late"),
        logs.log(),
    )
    assertNull(logs.log(TOMORROW))
    assertEquals("", model.now.note)
  }

  // Chips

  @Test
  fun `a flow tap sets, changes and clears, and the last thing takes the day with it`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.flow(FlowLevel.NONE)
    assertEquals(FlowLevel.NONE, model.now.flow)
    model.flow(FlowLevel.HEAVY)
    assertEquals(FlowLevel.HEAVY, model.now.flow)
    model.flow(FlowLevel.HEAVY)
    assertNull(model.now.flow)
    assertNull(logs.log())
  }

  @Test
  fun `a symptom tap toggles`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.symptom("cramps")
    assertEquals(setOf("cramps"), model.now.selected)
    model.symptom("cramps")
    assertEquals(emptySet<String>(), model.now.selected)
    assertNull(logs.log())
  }

  @Test
  fun `twenty quick toggles of different chips all land`() = runTest {
    val names = List(20) { "thing $it" }
    val logs = FakeLogRepository()
    val model = model(SlowLogs(logs))

    names.forEach { model.symptom(it) }
    advanceUntilIdle()

    assertEquals(names, logs.log()!!.symptoms)
  }

  @Test
  fun `twenty quick toggles all land in the database`() = runTest {
    val names = List(20) { "thing $it" }
    withDatabase { database ->
      val logs = RoomLogRepository(database)
      val writes = Writes(CoroutineScope(Dispatchers.IO))
      val model = LogViewModel(logs, words(), flowOf(TODAY), writes, splashes, SavedStateHandle())

      names.forEach { model.symptom(it) }

      // A save reads the database again after it has written, so the history can show the twenty
      // while the last one is still at it. All of them are over when one queued after them is, and
      // only then may the database be closed.
      withContext(Dispatchers.Default) { withTimeout(10.seconds) { writes.write {}.join() } }
      assertEquals(names, logs.log()!!.symptoms)
    }
  }

  // What fails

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

  @Test
  fun `a tap that cannot be saved is said, and is not shown as saved`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failSaves = true

    model.flow(FlowLevel.LIGHT)

    assertEquals(Failure.SAVE, failures.waiting.value)
    assertNull(model.now.flow)
    assertEquals(0, splashes.count.value)
  }

  @Test
  fun `a note that was saved but cannot be read back is told as a read`() = runTest {
    val logs = FailingLogs()
    val model = model(logs)
    logs.failReads = true

    model.type("heliotrope")
    model.onEvent(LogEvent.NoteLeft)

    assertEquals(Failure.READ, failures.waiting.value)
    assertFalse(model.now.noteUnkept)
  }

  @Test
  fun `after everything is deleted no typed note is left`() = runTest {
    val logs = FailingLogs()
    val replaced = MutableSharedFlow<Unit>()
    val model = model(logs, replaced = replaced)
    logs.failSaves = true
    model.type("heliotrope")
    model.onEvent(LogEvent.NoteLeft)
    model.type("heliotrope again")

    replaced.emit(Unit)
    advanceUntilIdle()

    assertEquals("", model.now.note)
    assertFalse(model.now.noteUnkept)
    logs.failSaves = false
    model.onEvent(LogEvent.NoteLeft)
    assertNull(logs.log())
  }

  // Add your own

  @Test
  fun `what is added is trimmed, kept as the user's own and selected`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.add("  sore knees ")

    assertEquals(listOf("sore knees"), settings.settings.first().customSymptoms)
    assertEquals("sore knees", model.now.symptoms.last())
    assertEquals(setOf("sore knees"), model.now.selected)
    assertEquals(1, splashes.count.value)
  }

  @Test
  fun `what is added is cut at forty characters, never through a character`() = runTest {
    val model = model()

    model.add("a".repeat(45))
    // The wave takes two places, the 40th and the 41st.
    model.add("b".repeat(39) + "🌊")

    assertEquals(
        listOf("a".repeat(40), "b".repeat(39)),
        settings.settings.first().customSymptoms,
    )
  }

  @Test
  fun `adding one that is there selects it and never takes it off`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.add("cramps")
    model.add("cramps")
    model.add("sore knees")
    model.add("sore knees")

    assertEquals(listOf("sore knees"), settings.settings.first().customSymptoms)
    assertEquals(listOf("cramps", "sore knees"), logs.log()!!.symptoms)
  }

  @Test
  fun `nothing is added for spaces`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.add("")
    model.add("   ")

    assertEquals(Settings(), settings.settings.first())
    assertNull(logs.log())
    assertEquals(0, splashes.count.value)
  }

  // The note

  @Test
  fun `the note shows at once and is saved within the wait, as typed`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type(" a ")

    assertEquals(" a ", model.now.note)
    assertNull(logs.log())
    advanceTimeBy(301)
    assertEquals(" a ", logs.log()!!.note)
  }

  @Test
  fun `a long stretch of typing is saved about every 300 ms, and the last text lands`() = runTest {
    val logs = CountingLogs(FakeLogRepository())
    val model = model(logs)

    var text = ""
    repeat(10) {
      text += "a"
      model.type(text)
      advanceTimeBy(100)
      runCurrent()
    }
    advanceUntilIdle()

    assertEquals(listOf("aaa", "aaaaaa", "aaaaaaaaa", "aaaaaaaaaa"), logs.notes)
  }

  @Test
  fun `leaving the note saves it at once`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type("a")
    model.onEvent(LogEvent.NoteLeft)

    assertEquals("a", logs.log()!!.note)
  }

  @Test
  fun `the note is saved when the view model goes in the middle of the wait`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type("a")
    advanceTimeBy(100)
    store.clear()

    assertEquals("a", logs.log()!!.note)
  }

  @Test
  fun `a note typed just before another day is shown lands on its own day`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type("a")
    model.show(YESTERDAY)

    assertEquals("a", logs.log()!!.note)
    assertNull(logs.log(YESTERDAY))
    assertEquals("", model.now.note)
    model.show(TODAY)
    assertEquals("a", model.now.note)
  }

  @Test
  fun `a note typed just before midnight lands on its own day`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type("a")
    today.value = TOMORROW

    assertEquals("a", logs.log()!!.note)
    assertNull(logs.log(TOMORROW))
    assertEquals("", model.now.note)
  }

  @Test
  fun `typing on another day saves what waits for the first`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type("a", TODAY)
    model.type("b", YESTERDAY)
    advanceUntilIdle()

    assertEquals("a", logs.log()!!.note)
    assertEquals("b", logs.log(YESTERDAY)!!.note)
  }

  @Test
  fun `clearing the note of a day with nothing else removes the day`() = runTest {
    val logs = FakeLogRepository(historyOf(dayLog(TODAY, note = "a")))
    val model = model(logs)

    model.type("")
    model.onEvent(LogEvent.NoteLeft)

    assertNull(logs.log())
  }

  @Test
  fun `slow saves never make the text jump back`() = runTest {
    val logs = FakeLogRepository()
    val model = unwatched(SlowLogs(logs))
    val seen = mutableListOf<String>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      model.state.onEach { it?.let { state -> seen += state.note } }.collect {}
    }

    var text = ""
    repeat(12) {
      text += "a"
      model.type(text)
      advanceTimeBy(250)
    }
    model.onEvent(LogEvent.NoteLeft)
    advanceUntilIdle()

    assertEquals(seen.sortedBy { it.length }, seen)
    assertEquals(text, model.now.note)
    assertEquals(text, logs.log()!!.note)
  }

  @Test
  fun `a stored note that changes shows once the typing is saved`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type("a")
    model.onEvent(LogEvent.NoteLeft)
    logs.saveDay(dayLog(TODAY, note = "from elsewhere"))

    assertEquals("from elsewhere", model.now.note)
  }

  @Test
  fun `a chip tap while typing keeps both`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.type("a")
    model.flow(FlowLevel.NONE)
    model.symptom("cramps")
    assertEquals("a", model.now.note)
    model.type("ab")
    advanceUntilIdle()

    assertEquals(dayLog(TODAY, FlowLevel.NONE, listOf("cramps"), "ab"), logs.log())
  }

  @Test
  fun `the note splashes when the day is logged, within the shared limit`() = runTest {
    val model = model()

    model.type("a")
    model.onEvent(LogEvent.NoteLeft)
    assertEquals(1, splashes.count.value)
    model.type("ab")
    model.onEvent(LogEvent.NoteLeft)
    assertEquals(1, splashes.count.value)
    time += 6.seconds
    model.type("")
    model.onEvent(LogEvent.NoteLeft)
    assertEquals(1, splashes.count.value)
  }

  // Did shark week start?

  private val question = StartedQuestion(TODAY, YESTERDAY, FlowLevel.LIGHT)

  private fun flowYesterday() = FakeLogRepository(historyOf(dayLog(YESTERDAY, FlowLevel.SPOTTING)))

  @Test
  fun `a flow that leaves the day uncovered asks, and yes adds the start`() = runTest {
    val logs = flowYesterday()
    val model = model(logs)

    model.flow(FlowLevel.LIGHT)
    assertEquals(question, model.now.question)
    model.onEvent(LogEvent.StartedAnswered(question, YESTERDAY))

    assertNull(model.now.question)
    assertEquals(listOf(SharkWeek(YESTERDAY, null)), logs.history.first().sharkWeeks)
  }

  @Test
  fun `not yet marks the run, and a second answer does nothing`() = runTest {
    val logs = flowYesterday()
    val model = model(logs)

    model.flow(FlowLevel.LIGHT)
    model.onEvent(LogEvent.StartedAnswered(question, null))
    model.onEvent(LogEvent.StartedAnswered(question, TODAY))

    val history = logs.history.first()
    assertEquals(setOf(YESTERDAY, TODAY), history.notStart)
    assertEquals(emptyList<SharkWeek>(), history.sharkWeeks)
  }

  @Test
  fun `closing the sheet writes nothing`() = runTest {
    val logs = flowYesterday()
    val model = model(logs)

    model.flow(FlowLevel.LIGHT)
    val before = logs.history.first()
    model.onEvent(LogEvent.SheetClosed(question))

    assertNull(model.now.question)
    assertEquals(before, logs.history.first())
  }

  @Test
  fun `none, a covered day and a symptom do not ask`() = runTest {
    val covered =
        FakeLogRepository(
            History(
                listOf(SharkWeek(YESTERDAY, null)),
                mapOf(TODAY to dayLog(TODAY, FlowLevel.HEAVY)),
            )
        )
    val model = model(covered)

    model.symptom("cramps")
    model.flow(FlowLevel.LIGHT)
    model.flow(FlowLevel.NONE)

    assertNull(model.now.question)
  }

  @Test
  fun `a question whose day a start has covered since does not come up`() = runTest {
    val logs = flowYesterday()
    val saved = SavedStateHandle()
    val model = model(logs, saved)

    model.flow(FlowLevel.LIGHT)
    logs.addStart(YESTERDAY)

    assertNull(model.now.question)
    assertNull(saved.get<String>("log.asked"))
  }

  @Test
  fun `a question whose day lost its flow does not come back`() = runTest {
    val logs = FakeLogRepository()
    val saved = SavedStateHandle()
    val model = model(logs, saved)

    model.flow(FlowLevel.LIGHT)
    logs.clearDay(TODAY)

    assertNull(model.now.question)
    assertNull(saved.get<String>("log.asked"))
    assertTrue(logs.history.first().logs.isEmpty())
  }
}
