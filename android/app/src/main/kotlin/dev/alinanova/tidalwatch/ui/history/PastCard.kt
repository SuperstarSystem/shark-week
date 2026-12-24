package dev.alinanova.tidalwatch.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.niceDate
import dev.alinanova.tidalwatch.ui.common.pluralWords
import dev.alinanova.tidalwatch.ui.common.widthOf
import dev.alinanova.tidalwatch.ui.theme.TidalCard

/** The room between a row's days and its length. */
private val DAYS_END = 10.dp

/** The web app's "Past shark weeks" card. */
@Composable
internal fun PastCard(
    past: List<PastSharkWeek>,
    onEvent: (HistoryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  TidalCard(modifier) {
    Column(Modifier.padding(18.dp)) {
      Text(
          stringResource(R.string.history_past_title),
          Modifier.padding(bottom = 8.dp).semantics { heading() },
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
      )
      if (past.isEmpty()) {
        Text(
            stringResource(R.string.history_nothing),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
      past.forEachIndexed { index, week ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PastRow(week, { onEvent(HistoryEvent.WeekTapped(week.start)) })
      }
      TidalOutlinedButton(
          { onEvent(HistoryEvent.AddEarlierTapped) },
          Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = BUTTON_HEIGHT),
      ) {
        Text(stringResource(R.string.button_add_earlier))
      }
    }
  }
}

/** With no-break spaces, so that a line of days breaks at the dash and not inside a date. */
private fun String.unbroken() = replace(' ', '\u00A0')

/**
 * The days of [week], with each date kept whole. A date too long for a line of its own, as some
 * languages write them with a large font, keeps its spaces: a word of it would be broken otherwise.
 */
@Composable
private fun days(week: PastSharkWeek, room: Dp): String {
  val start = niceDate(week.start)
  val end = week.end?.let { niceDate(it) }
  val whole =
      end?.let { stringResource(R.string.history_range, start.unbroken(), it.unbroken()) }
          ?: start.unbroken()
  // What cannot be broken: the parts between the ordinary spaces.
  val style = LocalTextStyle.current
  val fits = whole.split(' ').map { widthOf(it, style) }.all { it <= room }
  if (fits) return whole
  return end?.let { stringResource(R.string.history_range, start, it) } ?: start
}

/**
 * The days and how long after the one before, with the length beside them; under them when both do
 * not fit on a line, as with a large font.
 */
@Composable
private fun PastRow(week: PastSharkWeek, onClick: () -> Unit) {
  BoxWithConstraints { PastRowIn(week, maxWidth, onClick) }
}

@Composable
private fun PastRowIn(week: PastSharkWeek, room: Dp, onClick: () -> Unit) {
  val days = days(week, room - DAYS_END)
  val gap =
      week.daysAfterPrevious?.let { pluralWords(R.plurals.history_after, it, it) }
          ?: stringResource(R.string.history_first)
  val length =
      week.length?.let { pluralWords(R.plurals.history_length, it, it) }
          ?: stringResource(R.string.history_no_length)
  FlowRow(
      Modifier.fillMaxWidth()
          .clickable(role = Role.Button, onClick = onClick)
          .heightIn(min = 48.dp)
          .padding(vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.padding(end = DAYS_END)) {
      Text(days)
      Text(
          gap,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(length)
      // Says only that the row opens; the row is a button to a screen reader.
      Text(stringResource(R.string.history_chevron), Modifier.clearAndSetSemantics {})
    }
  }
}
