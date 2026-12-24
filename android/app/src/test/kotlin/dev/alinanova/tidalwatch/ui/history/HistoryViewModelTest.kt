package dev.alinanova.tidalwatch.ui.history

import androidx.lifecycle.SavedStateHandle
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.ui.common.RangeAnswer
import dev.alinanova.tidalwatch.ui.common.RangeDays
import dev.alinanova.tidalwatch.ui.common.Writes
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private val TODAY = LocalDate.parse("2024-03-20")

/** The day [days] after today, before it when negative. */
private fun day(days: Long) = TODAY.plusDays(days)

private fun date(text: String) = LocalDate.parse(text)

private fun month(text: String) = YearMonth.parse(text)

private fun weeks(vararg starts: Long) = starts.map { SharkWeek(day(it), null) }

private fun log(
    days: Long,
    flow: FlowLevel? = null,
    symptoms: List<String> = emptyList(),
    note: String = "",
) = day(days) to DayLog(day(days), flow, symptoms, note)

/** A day with no mark on it, up to today. */
private fun plain(date: LocalDate) =
    MonthDay(
        date = date,
        sharkWeek = false,
        flow = null,
        logged = false,
        today = date == TODAY,
        guess = false,
        tappable = date <= TODAY,
    )

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
  private val today = MutableStateFlow(TODAY)
  private val time = TestTimeSource()

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  /** A view model whose state is watched, as a screen would, for the length of the test. */
  private fun TestScope.model(
      logs: LogRepository = FakeLogRepository(),
      saved: SavedStateHandle = SavedStateHandle(),
  ): HistoryViewModel {
    val eager = UnconfinedTestDispatcher(testScheduler)
    val model = HistoryViewModel(logs, today, Writes(CoroutineScope(eager)), saved, time)
    model.weekStartsOn(DayOfWeek.SUNDAY)
    backgroundScope.launch(eager) { model.state.collect {} }
    return model
  }

  private val HistoryViewModel.now
    get() = state.value!!

  private fun HistoryViewModel.on(date: LocalDate) = now.days.single { it.date == date }

  private fun TestScope.stateOf(history: History) = model(FakeLogRepository(history)).now

  private fun TestScope.dayOf(history: History, days: Long = 0) =
      model(FakeLogRepository(history)).on(day(days))

  private suspend fun LogRepository.now() = history.first()

  /** As after the process was ended: a new handle with what the old one held. */
  private fun SavedStateHandle.restored() =
      SavedStateHandle(keys().associateWith { get<String>(it) })

  private fun HistoryViewModel.turnTo(wanted: YearMonth) {
    while (now.month > wanted) onEvent(HistoryEvent.PreviousMonthTapped)
    while (now.month < wanted) onEvent(HistoryEvent.NextMonthTapped)
  }

  // The month

  @Test
  fun `it starts on the current month`() = runTest {
    val state = stateOf(History())

    assertEquals(month("2024-03"), state.month)
    assertEquals(TODAY, state.today)
    assertNull(state.sheet)
  }

  @Test
  fun `the grid for a month starting on each weekday, with weeks starting on each region's day`() =
      runTest {
        val model = model()
        // A month that starts on each weekday, Monday to Sunday, with its length.
        val months =
            listOf(
                "2024-01" to 31,
                "2024-10" to 31,
                "2023-02" to 28,
                "2024-02" to 29,
                "2024-03" to 31,
                "2024-06" to 30,
                "2024-09" to 30,
            )

        // The empty cells before the 1st of each, in the same order.
        listOf(
                DayOfWeek.MONDAY to listOf(0, 1, 2, 3, 4, 5, 6),
                DayOfWeek.SUNDAY to listOf(1, 2, 3, 4, 5, 6, 0),
                DayOfWeek.SATURDAY to listOf(2, 3, 4, 5, 6, 0, 1),
            )
            .forEach { (firstDay, blanks) ->
              model.weekStartsOn(firstDay)
              months.zip(blanks).forEach { (grid, blank) ->
                val (text, length) = grid
                model.turnTo(month(text))

                assertEquals(firstDay, model.now.firstDay)
                assertEquals("$text, $firstDay", blank, model.now.blankDays)
                assertEquals(
                    text,
                    (1..length).map { month(text).atDay(it) },
                    model.now.days.map { it.date },
                )
              }
            }
      }

  @Test
  fun `the arrows go from December to January and back, with no limit`() = runTest {
    val model = model()
    model.turnTo(month("2023-12"))

    model.onEvent(HistoryEvent.NextMonthTapped)
    assertEquals(month("2024-01"), model.now.month)
    model.onEvent(HistoryEvent.PreviousMonthTapped)
    assertEquals(month("2023-12"), model.now.month)

    repeat(600) { model.onEvent(HistoryEvent.PreviousMonthTapped) }
    assertEquals(month("1973-12"), model.now.month)
    repeat(1200) { model.onEvent(HistoryEvent.NextMonthTapped) }
    assertEquals(month("2073-12"), model.now.month)
  }

  @Test
  fun `the month shown survives rotation and the process being ended`() = runTest {
    val saved = SavedStateHandle()
    val model = model(saved = saved)
    model.onEvent(HistoryEvent.PreviousMonthTapped)

    // Rotation keeps the handle.
    assertEquals(month("2024-02"), model(saved = saved).now.month)
    assertEquals(month("2024-02"), model(saved = saved.restored()).now.month)
  }

  @Test
  fun `the month stays when it turns, also one that was never changed`() = runTest {
    val saved = SavedStateHandle()
    val model = model(saved = saved)

    today.value = date("2024-04-01")

    assertEquals(month("2024-03"), model.now.month)
    assertEquals(date("2024-04-01"), model.now.today)
    assertEquals(month("2024-03"), model(saved = saved.restored()).now.month)
  }

  // The marks

  @Test
  fun `a day with nothing has no mark`() = runTest {
    val state = stateOf(History())

    assertEquals(state.days.map { plain(it.date) }, state.days)
  }

  @Test
  fun `shark week marks the days up to the end, or to today while active`() = runTest {
    val history = History(listOf(SharkWeek(day(-15), day(-12)), SharkWeek(day(-2), null)))

    val marked = stateOf(history).days.filter { it.sharkWeek }

    assertEquals(
        listOf(-15L, -14, -13, -12, -2, -1, 0).map { day(it) },
        marked.map { it.date },
    )
    assertEquals(plain(day(-15)).copy(sharkWeek = true), marked.first())
  }

  @Test
  fun `each flow from spotting to heavy gives its shade, and the dot`() = runTest {
    listOf(FlowLevel.SPOTTING, FlowLevel.LIGHT, FlowLevel.MEDIUM, FlowLevel.HEAVY).forEach {
      assertEquals(
          plain(day(-1)).copy(flow = it, logged = true),
          dayOf(History(logs = mapOf(log(-1, it))), -1),
      )
    }
  }

  @Test
  fun `none, a symptom or a note give the dot and no shade`() = runTest {
    val history =
        History(
            logs =
                mapOf(
                    log(-3, FlowLevel.NONE),
                    log(-2, symptoms = listOf("nausea")),
                    log(-1, note = "a note"),
                )
        )
    val model = model(FakeLogRepository(history))

    listOf(-3L, -2, -1).forEach {
      assertEquals(plain(day(it)).copy(logged = true), model.on(day(it)))
    }
  }

  @Test
  fun `the guess is marked in the month it falls in`() = runTest {
    val model = model(FakeLogRepository(History(weeks(-47, -19))))

    assertEquals(listOf(day(9)), model.now.days.filter { it.guess }.map { it.date })
    assertEquals(plain(day(9)).copy(guess = true), model.on(day(9)))
    model.onEvent(HistoryEvent.NextMonthTapped)
    assertEquals(emptyList<MonthDay>(), model.now.days.filter { it.guess })
  }

  @Test
  fun `a guess of today is marked, one before today is not`() = runTest {
    assertEquals(
        plain(TODAY).copy(guess = true),
        dayOf(History(weeks(-56, -28))),
    )
    assertEquals(
        emptyList<MonthDay>(),
        stateOf(History(weeks(-57, -29))).days.filter { it.guess },
    )
  }

  @Test
  fun `marks come together on one day`() = runTest {
    // Active today, with flow logged.
    val active = History(weeks(-2), mapOf(log(0, FlowLevel.HEAVY), log(-2, FlowLevel.NONE)))
    val model = model(FakeLogRepository(active))
    assertEquals(
        plain(TODAY).copy(sharkWeek = true, flow = FlowLevel.HEAVY, logged = true),
        model.on(TODAY),
    )
    assertEquals(plain(day(-2)).copy(sharkWeek = true, logged = true), model.on(day(-2)))

    // The guess is today, and something is logged on it.
    val guessed = History(weeks(-56, -28), mapOf(log(0, FlowLevel.LIGHT)))
    assertEquals(
        plain(TODAY).copy(guess = true, flow = FlowLevel.LIGHT, logged = true),
        dayOf(guessed),
    )
  }

  @Test
  fun `days after today cannot be tapped`() = runTest {
    val model = model()

    assertEquals((1..20).toList(), model.now.days.filter { it.tappable }.map { it.date.dayOfMonth })
    model.onEvent(HistoryEvent.NextMonthTapped)
    assertEquals(emptyList<MonthDay>(), model.now.days.filter { it.tappable })
    model.turnTo(month("2024-02"))
    assertEquals(29, model.now.days.count { it.tappable })

    today.value = date("2024-03-21")
    model.turnTo(month("2024-03"))
    assertEquals(21, model.now.days.count { it.tappable })
  }

  @Test
  fun `tapping a day writes nothing here`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.onEvent(HistoryEvent.DayTapped(TODAY))

    assertEquals(History(), logs.now())
    assertNull(model.now.sheet)
  }

  // The list

  @Test
  fun `the list is empty with nothing logged`() = runTest {
    assertEquals(emptyList<PastSharkWeek>(), stateOf(History()).past)
  }

  @Test
  fun `the list is newest first, with what each row's words need`() = runTest {
    val history =
        History(
            listOf(
                // "first one logged", and both ends counted
                SharkWeek(day(-40), day(-36)),
                // "3 days after the one before", "1 day"
                SharkWeek(day(-37), day(-37)),
                // "length not logged"
                SharkWeek(day(-9), null),
            )
        )

    assertEquals(
        listOf(
            PastSharkWeek(day(-9), null, length = null, daysAfterPrevious = 28),
            PastSharkWeek(day(-37), day(-37), length = 1, daysAfterPrevious = 3),
            PastSharkWeek(day(-40), day(-36), length = 5, daysAfterPrevious = null),
        ),
        stateOf(history).past,
    )
  }

  @Test
  fun `a length comes from the stored end, also one that makes no sense`() = runTest {
    val state = stateOf(History(listOf(SharkWeek(day(-40), day(-11)))))

    assertEquals(30, state.past.single().length)
  }

  // Edit and remove

  private val two = listOf(SharkWeek(day(-40), day(-36)), SharkWeek(day(-12), day(-8)))

  private fun TestScope.editing(logs: LogRepository, start: LocalDate = day(-12)) =
      model(logs).also { it.onEvent(HistoryEvent.WeekTapped(start)) }

  private val HistoryViewModel.edit
    get() = now.sheet as HistorySheet.Edit

  private fun saved(start: Long, end: Long?) =
      RangeAnswer.Save(RangeDays(day(start), end?.let { day(it) }))

  @Test
  fun `tapping a row opens it for editing, and saving changes it`() = runTest {
    val logs = FakeLogRepository(History(two))
    val model = editing(logs)
    assertEquals(SharkWeek(day(-12), day(-8)), model.edit.week)

    model.onEvent(HistoryEvent.EditAnswered(model.edit, saved(-13, -9)))

    assertNull(model.now.sheet)
    assertEquals(listOf(two[0], SharkWeek(day(-13), day(-9))), logs.now().sharkWeeks)
    assertEquals(day(-13), model.now.past.first().start)
  }

  @Test
  fun `an edited end that is cleared or does not fit is left out`() = runTest {
    listOf(null, -13L, 9L).forEach { end ->
      val logs = FakeLogRepository(History(two))
      val model = editing(logs)

      model.onEvent(HistoryEvent.EditAnswered(model.edit, saved(-12, end)))

      assertEquals(listOf(two[0], SharkWeek(day(-12), null)), logs.now().sharkWeeks)
    }
  }

  @Test
  fun `Remove takes it away at once, and leaves the logs`() = runTest {
    val logged = mapOf(log(-12, FlowLevel.LIGHT))
    val logs = FakeLogRepository(History(two, logged))
    val model = editing(logs)

    model.onEvent(HistoryEvent.EditAnswered(model.edit, RangeAnswer.Remove))

    assertNull(model.now.sheet)
    assertEquals(History(listOf(two[0]), logged), logs.now())
  }

  @Test
  fun `closing the edit sheet writes nothing`() = runTest {
    val logs = FakeLogRepository(History(two))
    val model = editing(logs)

    model.onEvent(HistoryEvent.SheetClosed(model.edit))

    assertNull(model.now.sheet)
    assertEquals(History(two), logs.now())
  }

  @Test
  fun `a second tap on the edit sheet does nothing`() = runTest {
    val logs = FakeLogRepository(History(two))
    val model = editing(logs)
    val sheet = model.edit

    model.onEvent(HistoryEvent.EditAnswered(sheet, saved(-13, -9)))
    model.onEvent(HistoryEvent.EditAnswered(sheet, RangeAnswer.Remove))
    model.onEvent(HistoryEvent.EditAnswered(sheet, saved(-20, null)))

    assertEquals(listOf(two[0], SharkWeek(day(-13), day(-9))), logs.now().sharkWeeks)
  }

  @Test
  fun `an open sheet survives the process being ended`() = runTest {
    val logs = FakeLogRepository(History(two))
    val saved = SavedStateHandle()
    model(logs, saved).onEvent(HistoryEvent.WeekTapped(day(-40)))

    assertEquals(HistorySheet.Edit(two[0]), model(logs, saved.restored()).now.sheet)
  }

  @Test
  fun `the edit sheet of a shark week that is gone closes, and stays closed`() = runTest {
    val logs = FakeLogRepository(History(two))
    val saved = SavedStateHandle()
    val model = model(logs, saved)
    model.onEvent(HistoryEvent.WeekTapped(day(-12)))

    logs.removeSharkWeek(day(-12))
    assertNull(model.now.sheet)
    logs.addStart(day(-12))

    assertNull(model.now.sheet)
  }

  // Add an earlier one

  private val HistoryViewModel.adding
    get() = now.sheet as HistorySheet.AddEarlier

  @Test
  fun `adding earlier ones asks again until cancelled`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)

    model.onEvent(HistoryEvent.AddEarlierTapped)
    assertEquals(HistorySheet.AddEarlier(0), model.adding)
    model.onEvent(HistoryEvent.RangeSaved(model.adding, saved(-60, -55)))
    assertEquals(HistorySheet.AddEarlier(1), model.adding)
    assertEquals(listOf(day(-60)), model.now.past.map { it.start })
    time += 1.seconds
    // An end more than 20 days after the start is dropped, as `validEnd` says.
    model.onEvent(HistoryEvent.RangeSaved(model.adding, saved(-32, -1)))
    model.onEvent(HistoryEvent.SheetClosed(model.adding))

    assertNull(model.now.sheet)
    assertEquals(
        listOf(SharkWeek(day(-60), day(-55)), SharkWeek(day(-32), null)),
        logs.now().sharkWeeks,
    )
  }

  @Test
  fun `the next sheet takes no Add until it has stood a second`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)
    model.onEvent(HistoryEvent.AddEarlierTapped)
    model.onEvent(HistoryEvent.RangeSaved(model.adding, saved(-100, -96)))

    time += 999.milliseconds
    model.onEvent(HistoryEvent.RangeSaved(model.adding, saved(-70, -66)))
    assertEquals(listOf(day(-100)), logs.now().starts)
    assertEquals(HistorySheet.AddEarlier(1), model.adding)

    time += 1.milliseconds
    model.onEvent(HistoryEvent.RangeSaved(model.adding, saved(-70, -66)))
    assertEquals(listOf(day(-100), day(-70)), logs.now().starts)
  }

  @Test
  fun `an add sheet opened again after a cancel takes Add at once`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)
    model.onEvent(HistoryEvent.AddEarlierTapped)
    model.onEvent(HistoryEvent.RangeSaved(model.adding, saved(-100, -96)))
    model.onEvent(HistoryEvent.SheetClosed(model.adding))

    model.onEvent(HistoryEvent.AddEarlierTapped)
    model.onEvent(HistoryEvent.RangeSaved(model.adding, saved(-70, -66)))

    assertEquals(listOf(day(-100), day(-70)), logs.now().starts)
  }

  @Test
  fun `a second tap on the add sheet does nothing`() = runTest {
    val logs = FakeLogRepository()
    val model = model(logs)
    model.onEvent(HistoryEvent.AddEarlierTapped)
    val first = model.adding

    model.onEvent(HistoryEvent.RangeSaved(first, saved(-100, -96)))
    model.onEvent(HistoryEvent.RangeSaved(first, saved(-70, -66)))
    // Nor does closing the sheet that has gone close the next one.
    model.onEvent(HistoryEvent.SheetClosed(first))

    assertEquals(listOf(day(-100)), logs.now().starts)
    assertEquals(HistorySheet.AddEarlier(1), model.adding)
  }
}
