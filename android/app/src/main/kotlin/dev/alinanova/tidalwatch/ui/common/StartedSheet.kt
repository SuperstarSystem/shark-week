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
import dev.alinanova.tidalwatch.words.flowLabel
import java.time.LocalDate

/**
 * The web app's `askStarted`. The day starts as the first of the run of flow days. [onNotYet] is
 * only for its button: closing the sheet is neither answer.
 */
@Composable
fun StartedSheet(
    question: StartedQuestion,
    today: LocalDate,
    onAnswer: (LocalDate?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  var day by
      rememberSaveable(question, stateSaver = LocalDateSaver) { mutableStateOf(question.first) }
  QuestionSheet(onDismiss, modifier) {
    StartedSheetContent(question, day, today, { day = it }, onAnswer)
  }
}

/** What [StartedSheet] shows. [onAnswer] gets the start, or null for "Not yet". */
@Composable
fun StartedSheetContent(
    question: StartedQuestion,
    day: LocalDate,
    today: LocalDate,
    onDay: (LocalDate) -> Unit,
    onAnswer: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
  QuestionContent(
      stringResource(R.string.ask_started_title),
      stringResource(R.string.ask_started_intro, flowLabel(question.flow)),
      buttons = {
        TidalOutlinedButton({ onAnswer(null) }) { Text(stringResource(R.string.button_not_yet)) }
        Button({ onAnswer(day) }) { Text(stringResource(R.string.button_yes_started)) }
      },
      modifier = modifier,
  ) {
    DateField(day, Days(today), onDay)
  }
}
