package dev.alinanova.tidalwatch.ui.common

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val TODAY = LocalDate.of(2024, 3, 20)
private val WEEK = SharkWeek(LocalDate.of(2024, 2, 12), LocalDate.of(2024, 2, 16))
private val ASKED =
    StartedQuestion(LocalDate.of(2024, 3, 5), LocalDate.of(2024, 3, 4), FlowLevel.LIGHT)

/** What each way of leaving a sheet answers. */
@RunWith(RobolectricTestRunner::class)
class SheetsTest {
  @get:Rule val compose = createComposeRule()

  private val answers = mutableListOf<Any?>()
  private var dismissals = 0

  private fun dismiss() {
    compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
        .onFirst()
        .performSemanticsAction(SemanticsActions.Dismiss)
    compose.waitForIdle()
  }

  private fun tap(text: String) = compose.onNodeWithText(text).performClick()

  private fun showStarted() = compose.setContent {
    TidalTheme(ThemeName.CLASSIC) {
      StartedSheet(ASKED, TODAY, { answers.add(it) }, { dismissals++ })
    }
  }

  @Test
  fun `a field of a shark week of an earlier year says the year`() {
    val week = SharkWeek(LocalDate.of(2023, 12, 29), LocalDate.of(2024, 1, 2))
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        val question = editRangeQuestion(week, TODAY)
        RangeSheetContent(question, question.days, {}, {}, {})
      }
    }

    // The field's own text, which is what a screen reader hears after the label.
    compose.onNodeWithText("Fri, Dec 29, 2023").assert(hasText("Started"))
    compose.onNodeWithText("Tue, Jan 2").assert(hasText("Ended (leave empty if you don't know)"))
  }

  @Test
  fun `yes answers the first day of the run`() {
    showStarted()

    tap("Yes, it started")

    assertEquals(listOf<Any?>(ASKED.first), answers)
    assertEquals(0, dismissals)
  }

  @Test
  fun `not yet answers no day`() {
    showStarted()

    tap("Not yet")

    assertEquals(listOf<Any?>(null), answers)
  }

  @Test
  fun `closing the started sheet is neither answer`() {
    showStarted()

    dismiss()

    assertEquals(emptyList<Any?>(), answers)
    assertEquals(1, dismissals)
  }

  @Test
  fun `the date sheet saves today unless another day is picked`() {
    compose.setContent {
      DateSheet(startDateQuestion(TODAY), { answers.add(it) }, { dismissals++ })
    }

    tap("Cancel")
    tap("Save")

    assertEquals(listOf<Any?>(TODAY), answers)
    assertEquals(1, dismissals)
  }

  @Test
  fun `an earlier one starts 28 days ago with no end`() {
    compose.setContent {
      RangeSheet(addRangeQuestion(TODAY), { answers.add(it) }, { dismissals++ })
    }

    compose.onNodeWithText("Remove").assertDoesNotExist()
    compose.onNodeWithText("Clear").assertDoesNotExist()
    tap("Add")
    dismiss()

    val days = RangeDays(TODAY.minusDays(28), null)
    assertEquals(listOf<Any?>(RangeAnswer.Save(days)), answers)
    assertEquals(1, dismissals)
  }

  @Test
  fun `editing can clear the end and remove`() {
    compose.setContent {
      RangeSheet(editRangeQuestion(WEEK, TODAY), { answers.add(it) }, { dismissals++ })
    }

    tap("Clear")
    tap("Save")
    tap("Remove")

    val cleared = RangeAnswer.Save(RangeDays(WEEK.start, null))
    assertEquals(listOf(cleared, RangeAnswer.Remove), answers)
  }

  @Test
  fun `typed days outlive the process, and a new round starts afresh`() {
    var round = 0
    val state = androidx.compose.runtime.mutableIntStateOf(0)
    val tester = StateRestorationTester(compose)
    tester.setContent {
      round = state.intValue
      val question = editRangeQuestion(WEEK, TODAY).copy(round = round)
      RangeSheet(question, { answers.add(it) }, {})
    }
    tap("Clear")

    tester.emulateSavedInstanceStateRestore()
    tap("Save")
    state.intValue = 1
    compose.waitForIdle()
    tap("Save")

    assertEquals(
        listOf<Any?>(
            RangeAnswer.Save(RangeDays(WEEK.start, null)),
            RangeAnswer.Save(RangeDays(WEEK.start, WEEK.end)),
        ),
        answers,
    )
  }

  @Test
  fun `a field opens the picker, and picking keeps the day`() {
    compose.setContent {
      DateSheet(startDateQuestion(TODAY), { answers.add(it) }, {})
    }

    tap("Wed, Mar 20")
    compose.onNodeWithText("Monday, March 4, 2024", substring = true).performClick()
    tap("OK")
    tap("Save")

    assertEquals(listOf<Any?>(LocalDate.of(2024, 3, 4)), answers)
  }

  @Test
  fun `the end picker refuses days before the start and after today`() {
    val start = LocalDate.of(2024, 3, 10)
    compose.setContent {
      DateSheet(endDateQuestion(TODAY, start), {}, {})
    }

    tap("Wed, Mar 20")

    fun day(text: String) = compose.onNodeWithText(text, substring = true)
    day("Saturday, March 9, 2024").assertIsNotEnabled()
    day("Sunday, March 10, 2024").assertIsEnabled()
    day("Wednesday, March 20, 2024").assertIsEnabled()
    day("Thursday, March 21, 2024").assertIsNotEnabled()
  }

  @Test
  fun `a sheet's buttons are as tall as Home's`() {
    lateinit var density: Density
    compose.setContent {
      density = LocalDensity.current
      RangeSheet(editRangeQuestion(WEEK, TODAY), {}, {})
    }

    with(density) {
      for (label in listOf("Cancel", "Remove", "Save")) {
        val height = compose.onNodeWithText(label).fetchSemanticsNode().size.height
        assertTrue("$label: $height", height >= 54.dp.roundToPx())
      }
    }
  }

  @Test
  fun `everything tappable is at least 48dp`() {
    lateinit var density: Density
    compose.setContent {
      density = LocalDensity.current
      RangeSheet(editRangeQuestion(WEEK, TODAY), {}, {})
    }

    val targets = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
    // Two fields, Clear and three buttons, and what Material adds to close the sheet.
    assertTrue(targets.size >= 6)
    with(density) {
      for (target in targets) {
        val bounds = target.touchBoundsInRoot
        assertTrue(bounds.toString(), minOf(bounds.width, bounds.height) >= 48.dp.roundToPx())
      }
    }
  }
}
