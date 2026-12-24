package dev.alinanova.tidalwatch.ui.history

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.RangeAnswer
import dev.alinanova.tidalwatch.ui.common.RangeDays
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What History says to a screen reader, and what its taps send. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class HistoryScreenTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<HistoryEvent>()

  private fun show(state: HistoryState) = compose.setContent {
    TidalTheme(ThemeName.CLASSIC) { HistoryScreen(state, { events += it }) }
  }

  private fun show(history: History) = show(historyStateOf(history))

  private fun node(text: String) = compose.onNodeWithText(text)

  private fun said(text: String) = compose.onNodeWithContentDescription(text)

  private fun tap(text: String) = node(text).performScrollTo().performClick()

  /** Everything read aloud by its own name: the days and the two arrows. */
  private fun descriptions(): List<String> =
      compose
          .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
          .fetchSemanticsNodes()
          .flatMap { it.config[SemanticsProperties.ContentDescription] }

  private fun textsOf(text: String) =
      compose.onNode(hasText(text)).fetchSemanticsNode().config[SemanticsProperties.Text].map {
        it.text
      }

  /** A date as a row shows it: its spaces do not break. */
  private fun date(text: String) = text.replace(' ', '\u00A0')

  private fun range(start: String, end: String) = "${date(start)} – ${date(end)}"

  private fun assertRow(days: String, gap: String, length: String) =
      assertEquals(listOf(days, gap, length), textsOf(days))

  @Test
  fun `a day with every mark says them all, in one go`() {
    show(HistoryMonths.everyMark)

    said(
            "Wednesday, March 20, 2024, shark week, heavy, something logged, " +
                "the guess for the next start, today"
        )
        .assertHasClickAction()
  }

  @Test
  @Config(qualifiers = "de-rDE-w411dp-h2000dp")
  fun `English words are listed the English way on a phone in another language`() {
    show(HistoryMonths.everyMark)

    // The date is the phone's own, the list of English words is not.
    said(
            "Mittwoch, 20. März 2024, shark week, heavy, something logged, " +
                "the guess for the next start, today"
        )
        .assertExists()
  }

  @Test
  fun `each mark is read on its own`() {
    show(HistoryMonths.typical)

    said("Thursday, March 7, 2024").assertExists()
    said("Wednesday, March 6, 2024, shark week").assertExists()
    said("Sunday, March 10, 2024, something logged").assertExists()
    // "none" is logged, and has no shade and no word.
    said("Tuesday, March 12, 2024, something logged").assertExists()
    said("Friday, March 15, 2024, spotting, something logged").assertExists()
    said("Wednesday, March 20, 2024, something logged, today").assertExists()
    said("Friday, March 29, 2024, the guess for the next start").assertExists()
  }

  @Test
  fun `only the days and the arrows have a name of their own`() {
    show(HistoryMonths.typical)

    // The squares of the legend and the weekday letters say nothing.
    val names = descriptions()
    assertEquals(2 + 31, names.size)
    assertTrue(names.containsAll(listOf("Previous month", "Next month")))
    for (letter in listOf("M", "T", "W", "F", "S")) node(letter).assertDoesNotExist()
  }

  @Test
  fun `a day up to today opens, a later one does not`() {
    show(HistoryMonths.typical)

    said("Sunday, March 10, 2024, something logged").performClick()
    said("Thursday, March 21, 2024").assertHasNoClickAction()

    assertEquals(
        listOf<HistoryEvent>(HistoryEvent.DayTapped(LocalDate.of(2024, 3, 10))),
        events,
    )
  }

  @Test
  @Config(qualifiers = "en-rUS-w360dp-h2000dp")
  fun `every day is a full target on a narrow phone`() {
    show(HistoryMonths.typical)

    val days =
        compose
            .onAllNodes(
                SemanticsMatcher("is a day") { node ->
                  node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                    "2024" in it
                  } == true
                }
            )
            .fetchSemanticsNodes()
    assertEquals(31, days.size)
    // At this density a pixel is a dp.
    for (day in days) {
      val size = day.boundsInRoot.size
      assertTrue(size.toString(), size.width >= 48f && size.height >= 48f)
    }
    assertEquals(20, days.count { SemanticsActions.OnClick in it.config })
  }

  @Test
  fun `the arrows turn the month`() {
    show(HistoryMonths.typical)

    node("March 2024").assertExists()
    said("Previous month").performClick()
    said("Next month").performClick()

    assertEquals(
        listOf(HistoryEvent.PreviousMonthTapped, HistoryEvent.NextMonthTapped),
        events,
    )
  }

  @Test
  fun `the words under the grid are the web app's`() {
    show(HistoryMonths.none)

    node(
            "Filled = shark week. Red shades = flow you logged, darker is heavier. " +
                "Dot = something logged. Dashed = the guess for the next start. " +
                "Tap a day to edit it."
        )
        .assertExists()
    for (word in listOf("spotting", "light", "medium", "heavy")) node(word).assertExists()
    node("none").assertDoesNotExist()
  }

  @Test
  fun `with nothing logged the list says so, and still offers an earlier one`() {
    show(HistoryMonths.none)

    node("Past shark weeks").assertExists()
    node("Nothing logged yet.").assertExists()
    tap("Add an earlier one")

    assertEquals(listOf<HistoryEvent>(HistoryEvent.AddEarlierTapped), events)
  }

  @Test
  fun `a row has the days, how long after the one before and how long`() {
    show(HistoryMonths.many)

    node("Nothing logged yet.").assertDoesNotExist()
    assertRow(range("Thu, Mar 7", "Mon, Mar 11"), "28 days after the one before", "5 days")
    assertRow(date("Thu, Oct 19"), "1 day after the one before", "length not logged")
    assertRow(range("Wed, Nov 15", "Wed, Nov 15"), "27 days after the one before", "1 day")
    assertRow(range("Wed, Sep 20", "Sun, Sep 24"), "first one logged", "5 days")
  }

  @Test
  fun `a row is named by its start`() {
    show(HistoryMonths.one)

    tap(date("Sat, Mar 2"))

    assertEquals(
        listOf<HistoryEvent>(HistoryEvent.WeekTapped(LocalDate.of(2024, 3, 2))),
        events,
    )
  }

  @Test
  fun `a past one is edited or removed in its sheet`() {
    val week = SharkWeek(LocalDate.of(2024, 3, 2), null)
    val state = historyStateOf(HistoryMonths.one, sheetKey = editKey(week.start))
    show(state)

    node("Edit this shark week").assertExists()
    node("Change the days, or remove it if it was a mistake.").assertExists()
    node("Remove").performClick()

    assertEquals(
        listOf<HistoryEvent>(
            HistoryEvent.EditAnswered(HistorySheet.Edit(week), RangeAnswer.Remove)
        ),
        events,
    )
  }

  @Test
  fun `an earlier one is added in its sheet`() {
    val sheet = HistorySheet.AddEarlier(0)
    show(historyStateOf(HistoryMonths.none).copy(sheet = sheet))

    node("Roughly is fine. Add as many as you remember, one at a time.").assertExists()
    node("Remove").assertDoesNotExist()
    node("Add").performClick()

    val days = RangeDays(HISTORY_TODAY.minusDays(28), null)
    assertEquals(
        listOf<HistoryEvent>(HistoryEvent.RangeSaved(sheet, RangeAnswer.Save(days))),
        events,
    )
  }

  @Test
  fun `Cancel closes a sheet`() {
    val sheet = HistorySheet.AddEarlier(0)
    show(historyStateOf(HistoryMonths.none).copy(sheet = sheet))

    node("Cancel").performClick()

    assertEquals(listOf<HistoryEvent>(HistoryEvent.SheetClosed(sheet)), events)
  }
}
