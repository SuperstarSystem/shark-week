package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate

/** The web app offers this many days back for an earlier shark week. */
private const val EARLIER_DAYS = 28L

/** A start day and, if known, an end day. */
data class RangeDays(val start: LocalDate, val end: LocalDate?)

/**
 * A question answered by the days of a shark week. [days] are what the fields start with. [round]
 * tells one asking from the next: give a new one to ask again with fresh fields.
 */
data class RangeQuestion(
    val title: String,
    val intro: String,
    val okLabel: String,
    val days: RangeDays,
    val today: LocalDate,
    val canRemove: Boolean = false,
    val round: Int = 0,
)

/** The answers of a [RangeSheet]; closing it gives none. */
sealed interface RangeAnswer {
  /** The days as typed: the end has not been checked against the start. */
  data class Save(val days: RangeDays) : RangeAnswer

  data object Remove : RangeAnswer
}

/** "Add an earlier one". */
@Composable
fun addRangeQuestion(today: LocalDate, round: Int = 0): RangeQuestion =
    RangeQuestion(
        title = stringResource(R.string.ask_add_title),
        intro = stringResource(R.string.ask_add_intro),
        okLabel = stringResource(R.string.button_add),
        days = RangeDays(today.minusDays(EARLIER_DAYS), null),
        today = today,
        round = round,
    )

/** "Edit this shark week". */
@Composable
fun editRangeQuestion(week: SharkWeek, today: LocalDate): RangeQuestion =
    RangeQuestion(
        title = stringResource(R.string.ask_edit_title),
        intro = stringResource(R.string.ask_edit_intro),
        okLabel = stringResource(R.string.button_save),
        days = RangeDays(week.start, week.end),
        today = today,
        canRemove = true,
    )

/** The web app's `askRange`. */
@Composable
fun RangeSheet(
    question: RangeQuestion,
    onAnswer: (RangeAnswer) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  // Keyed on what is asked, not on today: midnight must not undo a typed day.
  var days by
      rememberSaveable(question.title, question.round, stateSaver = RangeDaysSaver) {
        mutableStateOf(question.days)
      }
  QuestionSheet(onDismiss, modifier) {
    RangeSheetContent(question, days, { days = it }, onAnswer, onDismiss)
  }
}

/** What [RangeSheet] shows. */
@Composable
fun RangeSheetContent(
    question: RangeQuestion,
    days: RangeDays,
    onDays: (RangeDays) -> Unit,
    onAnswer: (RangeAnswer) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  QuestionContent(
      question.title,
      question.intro,
      buttons = {
        TidalOutlinedButton(onDismiss) { Text(stringResource(R.string.button_cancel)) }
        if (question.canRemove) {
          TidalOutlinedButton({ onAnswer(RangeAnswer.Remove) }, danger = true) {
            Text(stringResource(R.string.button_remove))
          }
        }
        Button({ onAnswer(RangeAnswer.Save(days)) }) { Text(question.okLabel) }
      },
      modifier = modifier,
  ) {
    DateField(
        days.start,
        Days(question.today),
        { onDays(days.copy(start = it)) },
        label = stringResource(R.string.field_started),
    )
    Column {
      DateField(
          days.end,
          Days(question.today),
          { onDays(days.copy(end = it)) },
          label = stringResource(R.string.field_ended),
          start = days.end ?: days.start,
      )
      if (days.end != null) {
        TextButton({ onDays(days.copy(end = null)) }, Modifier.align(Alignment.End)) {
          Text(stringResource(R.string.field_clear))
        }
      }
    }
  }
}
