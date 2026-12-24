package dev.alinanova.tidalwatch.ui.common

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// A month long past, as the picker marks the real current day.
private val TODAY = LocalDate.of(2024, 3, 20)
private val WEEK = SharkWeek(LocalDate.of(2024, 2, 12), LocalDate.of(2024, 2, 16))
/** Of an earlier year, so that its fields name it: the widest a field's date gets in English. */
private val OLD_WEEK = SharkWeek(LocalDate.of(2023, 9, 27), LocalDate.of(2023, 10, 4))

/** The sheets' content, on a surface of the sheet's colour: a sheet is a window of its own. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class SheetScreenshotTest {
  @get:Rule(order = 1) val compose = createComposeRule()

  private fun show(content: @Composable () -> Unit) = compose.setContent {
    TidalTheme(ThemeName.CLASSIC, dark = false) { Surface(color = sheetColor) { content() } }
  }

  private fun picture(name: String) = compose.captureGuarded("sheet-$name.png")

  @Test
  fun date() {
    show { DateSheetContent(startDateQuestion(TODAY), TODAY, {}, {}, {}) }
    picture("date")
  }

  @Test
  fun datePicker() {
    show { DateSheetContent(startDateQuestion(TODAY), TODAY, {}, {}, {}) }

    compose.onNodeWithText("Wed, Mar 20").performClick()
    // The picture is of the dialog's window, which opens a moment after the tap: wait until it is
    // there and the screen is still, so that the picture does not depend on when it is taken.
    compose.waitUntil { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
    compose.waitForIdle()

    compose.captureGuarded("sheet-date-picker.png", compose.onNode(isDialog()))
  }

  @Test
  fun rangeAdd() {
    show {
      val question = addRangeQuestion(TODAY)
      RangeSheetContent(question, question.days, {}, {}, {})
    }
    picture("range-add")
  }

  @Test
  fun rangeEdit() {
    show {
      val question = editRangeQuestion(WEEK, TODAY)
      RangeSheetContent(question, question.days, {}, {}, {})
    }
    picture("range-edit")
  }

  @Test
  fun rangeEditOfAnEarlierYear() {
    show {
      val question = editRangeQuestion(OLD_WEEK, TODAY)
      RangeSheetContent(question, question.days, {}, {}, {})
    }
    picture("range-edit-earlier-year")
  }

  @Test
  fun started() {
    val question =
        StartedQuestion(LocalDate.of(2024, 3, 19), LocalDate.of(2024, 3, 18), FlowLevel.LIGHT)
    show { StartedSheetContent(question, question.first, TODAY, {}, {}) }
    picture("started")
  }
}

/** The fullest sheet on a narrow phone with the largest font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class SheetLargeFontScreenshotTest {
  @get:Rule(order = 0) val fontSize = fontSizeRule { true }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() = RuntimeEnvironment.setQualifiers("+w360dp-h800dp")
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  private fun show(week: SharkWeek) = compose.setContent {
    TidalTheme(ThemeName.CLASSIC, dark = false) {
      Surface(color = sheetColor) {
        val question = editRangeQuestion(week, TODAY)
        RangeSheetContent(question, question.days, {}, {}, {})
      }
    }
  }

  @Test
  fun rangeEdit() {
    show(WEEK)

    compose.captureGuarded("sheet-range-edit-narrow-large-font.png")
  }

  @Test
  fun rangeEditOfAnEarlierYear() {
    show(OLD_WEEK)

    compose.captureGuarded("sheet-range-edit-earlier-year-narrow-large-font.png")
  }
}
