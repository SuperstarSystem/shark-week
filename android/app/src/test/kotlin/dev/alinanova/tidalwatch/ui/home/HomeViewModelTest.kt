package dev.alinanova.tidalwatch.ui.home

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.lists.HEADS_UP
import dev.alinanova.tidalwatch.core.lists.SHARK_FACTS
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.predict.factOfDay
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.RangeAnswer
import dev.alinanova.tidalwatch.ui.common.RangeDays
import dev.alinanova.tidalwatch.ui.common.SlowLogs
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import dev.alinanova.tidalwatch.ui.common.Writes
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val TODAY = LocalDate.parse("2024-03-20")

/** The day [days] after today, before it when negative. */
private fun day(days: Long) = TODAY.plusDays(days)

/** Starts 28 days apart, the last one [until] days short of the next guess. */
private fun regular(until: Long) =
    listOf(SharkWeek(day(until - 56), null), SharkWeek(day(until - 28), null))

private fun weeks(vararg starts: Long) = starts.map { SharkWeek(day(it), null) }

private fun log(days: Long, flow: FlowLevel? = null, vararg symptoms: String) =
    day(days) to DayLog(day(days), flow, symptoms.toList(), "")

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
  private val time = TestTimeSource()
  private val splashes = Splashes(time)
  private val today = MutableStateFlow(TODAY)

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  /** A view model whose state is watched, as a screen would, for the length of the test. */
  private fun TestScope.model(
      logs: LogRepository = FakeLogRepository(),
      settings: SettingsRepository = FakeSettingsRepository(),
      saved: SavedStateHandle = SavedStateHandle(),
  ): HomeViewModel {
    val eager = UnconfinedTestDispatcher(testScheduler)
    val writes = Writes(CoroutineScope(eager))
    val model = HomeViewModel(logs, settings, today, writes, splashes, saved)
    backgroundScope.launch(eager) { model.state.collect {} }
    return model
  }

  private val HomeViewModel.now
    get() = state.value!!

  private fun TestScope.stateOf(history: History, settings: Settings = Settings()) =
      model(FakeLogRepository(history), FakeSettingsRepository(settings)).now

  private fun TestScope.statusOf(sharkWeeks: List<SharkWeek>) = stateOf(History(sharkWeeks)).status

  private suspend fun LogRepository.now() = history.first()

  // Status

  @Test
  fun `with nothing logged there is nothing to guess from`() = runTest {
    assertEquals(HomeStatus.NoStart, statusOf(emptyList()))
  }

  @Test
  fun `one start, or gaps that do not count, need more`() = runTest {
    assertEquals(HomeStatus.NeedMore, statusOf(weeks(-11)))
    assertEquals(HomeStatus.NeedMore, statusOf(weeks(-25, -11)))
  }

  @Test
  fun `a start with no end is active for ten days after it`() = runTest {
    assertEquals(HomeStatus.Active(1, TODAY), statusOf(weeks(0)))
    assertEquals(HomeStatus.Active(11, day(-10)), statusOf(weeks(-10)))
    assertEquals(HomeStatus.NeedMore, statusOf(weeks(-11)))
    assertEquals(HomeStatus.NeedMore, statusOf(listOf(SharkWeek(day(-2), TODAY))))
  }

  @Test
  fun `days until the guess, with the range around it`() = runTest {
    assertEquals(HomeStatus.Ahead(1, 0, 3), statusOf(regular(1)))
    assertEquals(HomeStatus.Ahead(2, 0, 4), statusOf(regular(2)))
    assertEquals(HomeStatus.Ahead(9, 7, 11), statusOf(regular(9)))
  }

  @Test
  fun `on the guessed day it might start`() = runTest {
    assertEquals(HomeStatus.MaybeToday, statusOf(regular(0)))
  }

  @Test
  fun `past the guess it is a little late for two weeks`() = runTest {
    assertEquals(HomeStatus.Late, statusOf(regular(-1)))
    assertEquals(HomeStatus.Late, statusOf(regular(-14)))
    assertEquals(HomeStatus.LongAgo, statusOf(regular(-15)))
  }

  // Hints and banner

  private val nearStarts =
      listOf(
          log(-48, null, "headache"),
          log(-20, null, "headache"),
          log(-41, null, "tiredness"),
          log(-13, null, "tiredness"),
      )

  @Test
  fun `both hints show with a guess`() = runTest {
    val state =
        stateOf(
            History(
                listOf(SharkWeek(day(-46), day(-42)), SharkWeek(day(-18), day(-14))),
                nearStarts.toMap(),
            )
        )

    assertEquals("headache", state.hintBefore!!.name)
    assertEquals(2, state.hintBefore.offset)
    assertEquals("tiredness", state.hintAfter)
  }

  @Test
  fun `the hint from before needs a guess, the one from after does not`() = runTest {
    // The two starts are too close for their gap to count.
    val starts = listOf(SharkWeek(day(-22), day(-20)), SharkWeek(day(-12), day(-10)))
    val logs =
        listOf(
            log(-23, null, "headache"),
            log(-13, null, "headache"),
            log(-19, null, "tiredness"),
            log(-9, null, "tiredness"),
        )

    val state = stateOf(History(starts, logs.toMap()))

    assertEquals(HomeStatus.NeedMore, state.status)
    assertNull(state.hintBefore)
    assertEquals("tiredness", state.hintAfter)
  }

  @Test
  fun `no hints without a pattern`() = runTest {
    val state = stateOf(History(regular(5)))

    assertNull(state.hintBefore)
    assertNull(state.hintAfter)
  }

  @Test
  fun `the banner shows only in the heads-up window`() = runTest {
    assertNull(stateOf(History(regular(4))).headsUp)
    assertTrue(stateOf(History(regular(3))).headsUp in HEADS_UP)
    assertTrue(stateOf(History(regular(-3))).headsUp in HEADS_UP)
    assertNull(stateOf(History(regular(-4))).headsUp)
    assertTrue(stateOf(History(regular(7)), Settings(headsUpDays = 7)).headsUp in HEADS_UP)
    assertNull(stateOf(History(regular(2)), Settings(headsUpDays = 1)).headsUp)
    assertNull(stateOf(History(weeks(-28, 0))).headsUp)
  }

  @Test
  fun `the banner keeps its words through a day and changes with the date`() = runTest {
    val logs = FakeLogRepository(History(regular(2)))
    val model = model(logs)
    val first = model.now.headsUp

    logs.saveDay(log(0, null, "nausea").second)
    assertEquals(first, model.now.headsUp)
    assertEquals(first, model(logs).now.headsUp)

    today.value = day(1)
    assertNotEquals(first, model.now.headsUp)
  }

  // Start card

  @Test
  fun `the start card is about the latest uncovered flow day`() = runTest {
    val logs = listOf(log(-3, FlowLevel.SPOTTING), log(-2, FlowLevel.LIGHT))

    val state = stateOf(History(logs = logs.toMap()))

    assertEquals(StartCard(day(-2), FlowLevel.LIGHT), state.startCard)
  }

  @Test
  fun `no start card for old flow, a none, or while active`() = runTest {
    assertNull(stateOf(History(logs = mapOf(log(-4, FlowLevel.LIGHT)))).startCard)
    assertNull(stateOf(History(logs = mapOf(log(0, FlowLevel.NONE)))).startCard)
    assertNull(stateOf(History(weeks(-1), mapOf(log(-9, FlowLevel.LIGHT)))).startCard)
  }

  @Test
  fun `Check asks about the card's day, and Yes adds the chosen start`() = runTest {
    val logs = FakeLogRepository(History(logs = mapOf(log(-1, FlowLevel.SPOTTING))))
    val model = model(logs)

    model.onEvent(HomeEvent.CheckTapped(model.now.startCard!!.day))
    val sheet = model.now.sheet as HomeSheet.Started
    assertEquals(StartedQuestion(day(-1), day(-1), FlowLevel.SPOTTING), sheet.question)
    model.onEvent(HomeEvent.StartedAnswered(sheet, day(-2)))

    assertEquals(listOf(day(-2)), logs.now().starts)
    assertNull(model.now.sheet)
    assertNull(model.now.startCard)
    assertEquals(0, splashes.count.value)
  }

  @Test
  fun `Not yet marks every day of the run`() = runTest {
    val flows = listOf(-3L, -2, -1).map { log(it, FlowLevel.LIGHT) }
    val logs = FakeLogRepository(History(logs = flows.toMap()))
    val model = model(logs)

    model.onEvent(HomeEvent.CheckTapped(day(-1)))
    model.onEvent(HomeEvent.StartedAnswered(model.now.sheet as HomeSheet.Started, null))

    assertEquals(setOf(day(-3), day(-2), day(-1)), logs.now().notStart)
    assertNull(model.now.startCard)
    assertEquals(emptyList<SharkWeek>(), logs.now().sharkWeeks)
  }

  @Test
  fun `dismissing the started sheet writes nothing`() = runTest {
    val history = History(logs = mapOf(log(0, FlowLevel.LIGHT)))
    val logs = FakeLogRepository(history)
    val model = model(logs)

    model.onEvent(HomeEvent.CheckTapped(TODAY))
    model.onEvent(HomeEvent.SheetClosed(model.now.sheet!!))

    assertNull(model.now.sheet)
    assertEquals(history, logs.now())
  }

  @Test
  fun `the started sheet closes when its day loses its flow, and stays closed`() = runTest {
    val logs = FakeLogRepository(History(logs = mapOf(log(0, FlowLevel.LIGHT))))
    val saved = SavedStateHandle()
    val model = model(logs, saved = saved)
    model.onEvent(HomeEvent.CheckTapped(TODAY))

    logs.clearDay(TODAY)
    assertNull(model.now.sheet)
    logs.saveDay(log(0, FlowLevel.LIGHT).second)

    assertNull(model.now.sheet)
  }

  @Test
  fun `the started sheet is gone once a start covers its day`() = runTest {
    val logs = FakeLogRepository()
    val saved = SavedStateHandle()
    val model = model(logs, saved = saved)
    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.LIGHT))
    assertTrue(model.now.sheet is HomeSheet.Started)

    logs.addStart(day(-1))

    assertNull(model.now.sheet)
    assertNull(saved.get<String>("home.sheet"))
  }

  // Buttons

  @Test
  fun `Started saves the picked day`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.onEvent(HomeEvent.StartTapped)
    assertEquals(HomeSheet.Start, model.now.sheet)
    model.onEvent(HomeEvent.DateSaved(HomeSheet.Start, day(-1)))

    assertEquals(listOf(day(-1)), logs.now().starts)
    assertEquals(HomeStatus.Active(2, day(-1)), model.now.status)
    assertNull(model.now.sheet)
    assertEquals(0, splashes.count.value)
  }

  @Test
  fun `Ended ends the start that was active when the sheet opened`() = runTest {
    val logs = FakeLogRepository(History(weeks(-4)))
    val model = model(logs)

    model.onEvent(HomeEvent.EndTapped(day(-4)))
    val sheet = model.now.sheet!!
    logs.addStart(day(-1))
    model.onEvent(HomeEvent.DateSaved(sheet, day(-2)))

    assertEquals(
        listOf(SharkWeek(day(-4), day(-2)), SharkWeek(day(-1), null)),
        logs.now().sharkWeeks,
    )
    assertEquals(0, splashes.count.value)
  }

  @Test
  fun `an end before the start is not saved`() = runTest {
    val logs = FakeLogRepository(History(weeks(-4)))
    val model = model(logs)

    model.onEvent(HomeEvent.EndTapped(day(-4)))
    model.onEvent(HomeEvent.DateSaved(model.now.sheet!!, day(-5)))

    assertEquals(History(weeks(-4)), logs.now())
  }

  @Test
  fun `adding earlier ones asks again until cancelled`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.onEvent(HomeEvent.AddEarlierTapped)
    val first = model.now.sheet as HomeSheet.AddEarlier
    model.onEvent(rangeSaved(first, -60, -55))
    val second = model.now.sheet as HomeSheet.AddEarlier
    assertNotEquals(first, second)
    // An end more than 20 days after the start is dropped, as `validEnd` says.
    model.onEvent(rangeSaved(second, -32, -1))
    model.onEvent(HomeEvent.SheetClosed(model.now.sheet!!))

    assertNull(model.now.sheet)
    assertEquals(
        listOf(SharkWeek(day(-60), day(-55)), SharkWeek(day(-32), null)),
        logs.now().sharkWeeks,
    )
    assertEquals(0, splashes.count.value)
  }

  private fun rangeSaved(sheet: HomeSheet.AddEarlier, start: Long, end: Long) =
      HomeEvent.RangeSaved(sheet, RangeAnswer.Save(RangeDays(day(start), day(end))))

  @Test
  fun `a second tap on a sheet's button does nothing`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.onEvent(HomeEvent.StartTapped)
    model.onEvent(HomeEvent.DateSaved(HomeSheet.Start, day(-40)))
    model.onEvent(HomeEvent.DateSaved(HomeSheet.Start, day(-1)))
    model.onEvent(HomeEvent.AddEarlierTapped)
    val first = model.now.sheet as HomeSheet.AddEarlier
    model.onEvent(rangeSaved(first, -100, -96))
    model.onEvent(rangeSaved(first, -70, -66))
    // Nor does closing the sheet that has gone close the next one.
    model.onEvent(HomeEvent.SheetClosed(first))

    assertEquals(listOf(day(-100), day(-40)), logs.now().starts)
    assertEquals(HomeSheet.AddEarlier(1), model.now.sheet)
  }

  @Test
  fun `an answered question cannot be answered again`() = runTest {
    val logs = FakeLogRepository(History(logs = mapOf(log(0, FlowLevel.LIGHT))))
    val model = model(logs)
    model.onEvent(HomeEvent.CheckTapped(TODAY))
    val sheet = model.now.sheet as HomeSheet.Started

    model.onEvent(HomeEvent.StartedAnswered(sheet, TODAY))
    model.onEvent(HomeEvent.StartedAnswered(sheet, null))

    assertEquals(emptySet<LocalDate>(), logs.now().notStart)
  }

  @Test
  fun `today with a log is marked for editing`() = runTest {
    val logs = FakeLogRepository(History(logs = mapOf(log(-1, null, "nausea"))))
    val model = model(logs)
    assertFalse(model.now.loggedToday)

    logs.saveDay(log(0, null, "nausea").second)

    assertTrue(model.now.loggedToday)
  }

  @Test
  fun `Log today writes nothing here`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.onEvent(HomeEvent.LogTapped(TODAY))

    assertEquals(History(), logs.now())
    assertNull(model.now.sheet)
  }

  // Quick card

  @Test
  fun `flow chips show within three days of the guess`() = runTest {
    assertFalse(stateOf(History(regular(4))).quick.flows)
    assertTrue(stateOf(History(regular(3))).quick.flows)
    assertTrue(stateOf(History(regular(-3))).quick.flows)
    assertFalse(stateOf(History(regular(-4))).quick.flows)
    assertFalse(stateOf(History()).quick.flows)
  }

  @Test
  fun `flow chips show while active`() = runTest {
    assertTrue(stateOf(History(weeks(-4))).quick.flows)
  }

  @Test
  fun `a logged none keeps the flow chips, and tapping it again clears the day`() = runTest {
    val logs = FakeLogRepository(History(logs = mapOf(log(0, FlowLevel.LIGHT))))
    val model = model(logs)

    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.NONE))
    assertTrue(model.now.quick.flows)
    assertEquals(FlowLevel.NONE, model.now.quick.flow)
    assertNull(model.now.sheet)

    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.NONE))
    assertFalse(model.now.quick.flows)
    assertEquals(emptyMap<LocalDate, DayLog>(), logs.now().logs)
  }

  @Test
  fun `the symptoms are the most used, then today's others in order`() = runTest {
    val often =
        listOf("nausea", "cramps", "anxious", "headache", "bloating", "cravings").flatMap {
          listOf(it, it)
        }
    val logs =
        often.chunked(2).mapIndexed { i, (name, _) -> log(-20L - i, null, name) } +
            often.chunked(2).mapIndexed { i, (name, _) -> log(-40L - i, null, name) } +
            log(0, null, "sore knees", "nausea", "cold hands")

    val quick = stateOf(History(logs = logs.toMap())).quick

    assertEquals(
        listOf("nausea", "anxious", "bloating", "cramps", "cravings", "headache") +
            listOf("sore knees", "cold hands"),
        quick.symptoms,
    )
    assertEquals(setOf("sore knees", "nausea", "cold hands"), quick.selected)
  }

  @Test
  fun `with nothing logged the first six built-in symptoms are offered`() = runTest {
    assertEquals(DEFAULT_SYMPTOMS.take(6), stateOf(History()).quick.symptoms)
  }

  @Test
  fun `a flow tap saves, clears on the same chip and keeps the rest of the day`() = runTest {
    val logs = FakeLogRepository(History(weeks(-2), mapOf(log(0, null, "cramps"))))
    val model = model(logs)

    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.MEDIUM))
    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.HEAVY))
    assertEquals(FlowLevel.HEAVY, model.now.quick.flow)
    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.HEAVY))

    assertEquals(mapOf(log(0, null, "cramps")), logs.now().logs)
    // A day covered by a shark week is not asked about.
    assertNull(model.now.sheet)
  }

  @Test
  fun `a flow tap that leaves the day uncovered asks whether it started`() = runTest {
    val logs = FakeLogRepository(History(logs = mapOf(log(-1, FlowLevel.SPOTTING))))
    val model = model(logs)

    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.LIGHT))

    val question = StartedQuestion(TODAY, day(-1), FlowLevel.LIGHT)
    assertEquals(HomeSheet.Started(question), model.now.sheet)
  }

  @Test
  fun `a tap belongs to the day that was shown`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)
    val shown = model.now.today
    today.value = day(1)

    model.onEvent(HomeEvent.FlowTapped(shown, FlowLevel.NONE))
    model.onEvent(HomeEvent.SymptomTapped(shown, "cramps"))

    assertEquals(mapOf(log(0, FlowLevel.NONE, "cramps")), logs.now().logs)
  }

  @Test
  fun `symptom taps toggle and never ask`() = runTest {
    val history = History(logs = mapOf(log(0, FlowLevel.LIGHT)))
    val logs = FakeLogRepository(history)
    val model = model(logs)

    model.onEvent(HomeEvent.SymptomTapped(TODAY, "cramps"))
    assertEquals(setOf("cramps"), model.now.quick.selected)
    model.onEvent(HomeEvent.SymptomTapped(TODAY, "cramps"))

    assertEquals(history, logs.now())
    assertNull(model.now.sheet)
  }

  // Splash

  @Test
  fun `a tap that leaves the day logged splashes, at most once in five seconds`() = runTest {
    val model = model()
    val tap = HomeEvent.SymptomTapped(TODAY, "cramps")

    model.onEvent(tap)
    assertEquals(1, splashes.count.value)
    time += 4.seconds + 999.milliseconds
    model.onEvent(HomeEvent.FlowTapped(TODAY, FlowLevel.NONE))
    assertEquals(1, splashes.count.value)
    time += 1.milliseconds
    model.onEvent(HomeEvent.SymptomTapped(TODAY, "nausea"))
    assertEquals(2, splashes.count.value)
  }

  @Test
  fun `a removal does not splash`() = runTest {
    val model = model(FakeLogRepository(History(logs = mapOf(log(0, null, "cramps")))))

    model.onEvent(HomeEvent.SymptomTapped(TODAY, "cramps"))

    assertEquals(0, splashes.count.value)
  }

  // Loading, the day and saved state

  @Test
  fun `the state is null until both repositories have emitted`() = runTest {
    val history = MutableSharedFlow<History>()
    val chosen = MutableSharedFlow<Settings>()
    val logs =
        object : LogRepository by FakeLogRepository() {
          override val history = history
        }
    val settings =
        object : SettingsRepository by FakeSettingsRepository() {
          override val settings = chosen
        }

    model(logs, settings).state.test {
      assertNull(awaitItem())
      history.emit(History())
      expectNoEvents()
      chosen.emit(Settings())

      assertEquals(HomeStatus.NoStart, awaitItem()!!.status)
    }
  }

  @Test
  fun `the state follows the day`() = runTest {
    val model = model(FakeLogRepository(History(regular(2))))
    assertEquals(factOfDay(TODAY, SHARK_FACTS), model.now.fact)

    today.value = day(2)

    assertEquals(day(2), model.now.today)
    assertEquals(HomeStatus.MaybeToday, model.now.status)
    assertEquals(factOfDay(day(2), SHARK_FACTS), model.now.fact)
  }

  @Test
  fun `each open sheet survives the process being ended`() = runTest {
    val logs = FakeLogRepository(History(weeks(-4), mapOf(log(-20, FlowLevel.LIGHT))))
    val opened =
        listOf(
            HomeEvent.StartTapped,
            HomeEvent.EndTapped(day(-4)),
            HomeEvent.AddEarlierTapped,
            HomeEvent.CheckTapped(day(-20)),
        )

    for (event in opened) {
      val saved = SavedStateHandle()
      val first = model(logs, saved = saved)
      first.onEvent(event)
      val kept = saved.keys().associateWith { saved.get<Any>(it) }
      // Strings only, which a Bundle takes.
      assertTrue(kept.values.all { it is String })

      assertEquals(first.now.sheet, model(logs, saved = SavedStateHandle(kept)).now.sheet)
    }
  }

  @Test
  fun `twenty quick taps on different chips all land`() = runTest {
    val logs = FakeLogRepository()
    val model = model(SlowLogs(logs))
    val names = (1..20).map { "symptom $it" }

    for (name in names) model.onEvent(HomeEvent.SymptomTapped(TODAY, name))
    advanceUntilIdle()

    assertEquals(names, logs.now().logs.getValue(TODAY).symptoms)
  }
}
