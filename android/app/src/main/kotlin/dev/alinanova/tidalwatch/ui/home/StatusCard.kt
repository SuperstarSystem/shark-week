package dev.alinanova.tidalwatch.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.englishPluralResource
import dev.alinanova.tidalwatch.ui.common.niceDate
import dev.alinanova.tidalwatch.ui.theme.TidalCard
import dev.alinanova.tidalwatch.words.Message
import dev.alinanova.tidalwatch.words.ReminderKind
import dev.alinanova.tidalwatch.words.reminderTexts
import dev.alinanova.tidalwatch.words.symptomLabel
import java.time.LocalDate

/** The status, its hints and the banner. A screen reader takes the card as one. */
@Composable
internal fun StatusCard(state: HomeState, modifier: Modifier = Modifier) {
  TidalCard(modifier.fillMaxWidth()) {
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      val (status, sub) = words(state.status)
      Text(
          status,
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.SemiBold,
      )
      Sub(sub)
      state.hintBefore?.let {
        Sub(
            englishPluralResource(
                R.plurals.hint_before,
                it.offset,
                symptomLabel(it.name),
                it.offset,
            )
        )
      }
      state.hintAfter?.let { Sub(stringResource(R.string.hint_after, symptomLabel(it))) }
      if (state.headsUp) Banner(headsUp(state.today), Modifier.padding(top = 6.dp))
    }
  }
}

/** The heads-up of [today], in the app's language. */
@Composable
private fun headsUp(today: LocalDate): Message {
  val texts = reminderTexts()
  return texts.at(ReminderKind.HEADS_UP, headsUpIndex(today, texts.count(ReminderKind.HEADS_UP)))
}

/** The status line and the line under it. */
@Composable
private fun words(status: HomeStatus): Pair<String, String> =
    when (status) {
      is HomeStatus.Active ->
          // As text: a number would be written in the phone's own digits.
          stringResource(R.string.status_active, status.day.toString()) to
              stringResource(R.string.status_active_sub, niceDate(status.started))
      is HomeStatus.Ahead ->
          englishPluralResource(R.plurals.status_ahead, status.days, status.days) to
              stringResource(
                  R.string.status_ahead_sub,
                  status.low.toString(),
                  status.high.toString(),
              )
      HomeStatus.MaybeToday -> fixed(R.string.status_today, R.string.status_today_sub)
      HomeStatus.Late -> fixed(R.string.status_late, R.string.status_late_sub)
      HomeStatus.LongAgo -> fixed(R.string.status_long_ago, R.string.status_long_ago_sub)
      HomeStatus.NeedMore -> fixed(R.string.status_not_enough, R.string.status_need_more_sub)
      HomeStatus.NoStart -> fixed(R.string.status_not_enough, R.string.status_no_start_sub)
    }

@Composable private fun fixed(status: Int, sub: Int) = stringResource(status) to stringResource(sub)

@Composable
private fun Sub(text: String) {
  Text(
      text,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodyMedium,
  )
}

/** The web app's heads-up banner, on its --warn colours. */
@Composable
private fun Banner(message: Message, modifier: Modifier = Modifier) {
  Column(
      modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(14.dp))
          .padding(horizontal = 14.dp, vertical = 12.dp),
  ) {
    val color = MaterialTheme.colorScheme.onTertiaryContainer
    Text(message.title, color = color, fontWeight = FontWeight.Bold)
    Text(message.body, color = color)
  }
}
