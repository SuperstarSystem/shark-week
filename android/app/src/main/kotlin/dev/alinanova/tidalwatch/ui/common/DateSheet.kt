package dev.alinanova.tidalwatch.ui.common

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import java.time.LocalDate

/** The web app's `askDate`. The day starts as today. */
@Composable
fun DateSheet(
    question: DateQuestion,
    onSave: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  // Keyed on what is asked, not on today: midnight must not undo a picked day.
  var day by
      rememberSaveable(question.title, stateSaver = LocalDateSaver) {
        mutableStateOf(question.today)
      }
  QuestionSheet(onDismiss, modifier) {
    DateSheetContent(question, day, { day = it }, onSave, onDismiss)
  }
}

/** What [DateSheet] shows. */
@Composable
fun DateSheetContent(
    question: DateQuestion,
    day: LocalDate,
    onDay: (LocalDate) -> Unit,
    onSave: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  QuestionContent(
      question.title,
      question.intro,
      buttons = {
        TidalOutlinedButton(onDismiss) { Text(stringResource(R.string.button_cancel)) }
        Button({ onSave(day) }) { Text(stringResource(R.string.button_save)) }
      },
      modifier = modifier,
  ) {
    DateField(day, Days(question.today, question.earliest), onDay)
  }
}
