package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.ui.common.QuestionContent
import dev.alinanova.tidalwatch.ui.common.QuestionSheet
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.dateWithYear
import dev.alinanova.tidalwatch.ui.common.englishPluralResource

/** The sheet for a looked-at file: the question before it is loaded, or why it cannot be. */
@Composable
internal fun BackupSheets(
    looked: BackupLooked?,
    onEvent: (BackupEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  if (looked == null) return
  QuestionSheet({ onEvent(BackupEvent.Closed) }, modifier) { BackupSheetContent(looked, onEvent) }
}

/** What [BackupSheets] shows. */
@Composable
internal fun BackupSheetContent(
    looked: BackupLooked,
    onEvent: (BackupEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  when (looked) {
    is BackupLooked.Holds -> LoadQuestion(looked, onEvent, modifier)
    BackupLooked.NotABackup -> Refusal(R.string.backup_not_a_backup, onEvent, modifier)
    BackupLooked.TooNew -> Refusal(R.string.backup_too_new, onEvent, modifier)
    BackupLooked.TooBig -> Refusal(R.string.backup_too_big, onEvent, modifier)
    BackupLooked.Unreadable -> Refusal(R.string.backup_unreadable, onEvent, modifier)
  }
}

/** The web app's question. What the file holds is said too, so that the right one is seen. */
@Composable
private fun LoadQuestion(
    file: BackupLooked.Holds,
    onEvent: (BackupEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  QuestionContent(
      stringResource(R.string.ask_load_title),
      stringResource(R.string.ask_load_intro),
      buttons = {
        TidalOutlinedButton({ onEvent(BackupEvent.Closed) }) {
          Text(stringResource(R.string.button_cancel))
        }
        TidalOutlinedButton({ onEvent(BackupEvent.LoadConfirmed) }) {
          Text(stringResource(R.string.button_load_it))
        }
      },
      modifier = modifier,
  ) {
    val weeks = file.summary.sharkWeeks
    val days = file.summary.loggedDays
    Line(
        stringResource(
            R.string.ask_load_holds,
            englishPluralResource(R.plurals.backup_shark_weeks, weeks, weeks),
            englishPluralResource(R.plurals.backup_logged_days, days, days),
        )
    )
    file.savedOn?.let {
      val date = dateWithYear(it, LocalConfiguration.current.locales[0])
      Line(stringResource(R.string.ask_load_saved_on, date))
    }
  }
}

@Composable
private fun Line(text: String, modifier: Modifier = Modifier) {
  Text(text, modifier, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Refusal(why: Int, onEvent: (BackupEvent) -> Unit, modifier: Modifier = Modifier) {
  QuestionContent(
      stringResource(R.string.backup_refused_title),
      stringResource(why),
      buttons = {
        TidalOutlinedButton({ onEvent(BackupEvent.Closed) }) {
          Text(stringResource(R.string.button_ok))
        }
      },
      modifier = modifier,
  ) {}
}
