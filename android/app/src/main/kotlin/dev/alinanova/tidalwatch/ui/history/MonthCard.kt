package dev.alinanova.tidalwatch.ui.history

import android.icu.text.ListFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.localNumber
import dev.alinanova.tidalwatch.ui.theme.LocalFlowColors
import dev.alinanova.tidalwatch.ui.theme.SharkWeekColors
import dev.alinanova.tidalwatch.ui.theme.TidalCard
import dev.alinanova.tidalwatch.ui.theme.sharkWeekColors
import dev.alinanova.tidalwatch.words.flowLabel
import dev.alinanova.tidalwatch.words.wordsLocale

private const val WEEK_DAYS = 7
private const val DOT_ALPHA = 0.8f

/** The smallest touch target, and so the narrowest and lowest a day can be. */
private val DAY_SIZE = 48.dp

/** How far the card's text is from its edge. The grid comes nearer: see [GRID_INSET]. */
private val CARD_PADDING = 18.dp

/** How far the grid is from the card's edge, so that seven days fit a narrow phone. */
internal val GRID_INSET = 2.dp

/** The narrowest the grid can be with every day a full touch target. */
internal val GRID_WIDTH = DAY_SIZE * WEEK_DAYS

/** The visible square is drawn this far inside its cell. The ring for today goes in the gap. */
private val SQUARE_INSET = 2.dp
private val SQUARE_CORNER = 12.dp

/** The web app's calendar card: the month, its days, what the marks mean and the flow shades. */
@Composable
internal fun MonthCard(
    state: HistoryState,
    onEvent: (HistoryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  TidalCard(modifier) {
    Column(Modifier.padding(vertical = CARD_PADDING)) {
      MonthHeader(state, onEvent)
      MonthGrid(state, onEvent)
      MonthLegend()
    }
  }
}

@Composable
private fun MonthHeader(state: HistoryState, onEvent: (HistoryEvent) -> Unit) {
  Row(
      Modifier.padding(start = CARD_PADDING, end = CARD_PADDING, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    ArrowButton(
        stringResource(R.string.history_previous_arrow),
        stringResource(R.string.history_previous_month),
        { onEvent(HistoryEvent.PreviousMonthTapped) },
    )
    Text(
        monthLabel(state.month, LocalConfiguration.current.locales[0]),
        Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
        textAlign = TextAlign.Center,
        fontWeight = FontWeight.Bold,
    )
    ArrowButton(
        stringResource(R.string.history_next_arrow),
        stringResource(R.string.history_next_month),
        { onEvent(HistoryEvent.NextMonthTapped) },
    )
  }
}

@Composable
private fun ArrowButton(arrow: String, name: String, onClick: () -> Unit) {
  TidalOutlinedButton(
      onClick,
      Modifier.widthIn(min = BUTTON_HEIGHT).heightIn(min = BUTTON_HEIGHT).semantics {
        contentDescription = name
      },
  ) {
    Text(arrow, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
  }
}

/** Seven columns with no gaps between the cells, so that each cell is a full touch target. */
@Composable
private fun MonthGrid(state: HistoryState, onEvent: (HistoryEvent) -> Unit) {
  Column(Modifier.padding(horizontal = GRID_INSET)) {
    // Every day says its own weekday, so the letters are only for the eye.
    Row(Modifier.clearAndSetSemantics {}) {
      for (letter in weekdayLetters(state.firstDay, LocalConfiguration.current.locales[0])) {
        Text(
            letter,
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
        )
      }
    }
    val colors = MaterialTheme.colorScheme
    val flow = LocalFlowColors.current
    // A wallpaper's primary colour can be a red close to a flow shade: see sharkWeekColors.
    val shark = remember(colors, flow) { sharkWeekColors(colors, flow) }
    val cells: List<MonthDay?> = List(state.blankDays) { null } + state.days
    for (week in cells.chunked(WEEK_DAYS)) {
      Row {
        for (day in week) {
          if (day == null) Spacer(Modifier.weight(1f))
          else
              DayCell(
                  day,
                  shark,
                  { onEvent(HistoryEvent.DayTapped(day.date)) },
                  Modifier.weight(1f),
              )
        }
        repeat(WEEK_DAYS - week.size) { Spacer(Modifier.weight(1f)) }
      }
    }
  }
}

/** One day, one thing to a screen reader. */
@Composable
private fun DayCell(
    day: MonthDay,
    shark: SharkWeekColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val shade = day.flow?.let { LocalFlowColors.current[it] }
  val fill = shade?.container ?: if (day.sharkWeek) shark.fill else colors.surface
  val content = shade?.content ?: if (day.sharkWeek) shark.onFill else colors.onSurface
  val edge =
      if (day.sharkWeek) shark.fill else if (day.guess) colors.primary else colors.outlineVariant
  val description = readAloud(day)
  Box(
      modifier
          .heightIn(min = DAY_SIZE)
          .semantics(mergeDescendants = true) { contentDescription = description }
          .then(if (day.tappable) Modifier.clickable(onClick = onClick) else Modifier),
      // The square fills the cell, also when a large number makes the cell taller.
      propagateMinConstraints = true,
  ) {
    Box(
        Modifier.todayRing(day.today, colors.onSurface)
            .padding(SQUARE_INSET)
            .background(fill, RoundedCornerShape(SQUARE_CORNER))
            .then(
                if (day.guess) Modifier.dashedBorder(edge)
                else Modifier.border(1.dp, edge, RoundedCornerShape(SQUARE_CORNER))
            ),
        contentAlignment = Alignment.Center,
    ) {
      Text(
          localNumber(day.date.dayOfMonth),
          // The room under the number is the dot's, and as much above keeps the number central.
          Modifier.padding(vertical = 10.dp).clearAndSetSemantics {},
          color = content,
          fontWeight = if (day.sharkWeek || shade != null) FontWeight.Bold else null,
          maxLines = 1,
          softWrap = false,
          style = MaterialTheme.typography.bodyLarge,
      )
      if (day.logged) {
        Box(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .size(6.dp)
                .background(content.copy(alpha = DOT_ALPHA), CircleShape)
        )
      }
    }
  }
}

/** The web app's 2px outline around today, outside the square and its border. */
private fun Modifier.todayRing(today: Boolean, color: Color) =
    if (today) {
      border(SQUARE_INSET, color, RoundedCornerShape(SQUARE_CORNER + SQUARE_INSET))
    } else {
      this
    }

/** The web app's dashed border for the guess. */
private fun Modifier.dashedBorder(color: Color) = drawBehind {
  val width = 2.dp.toPx()
  val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))
  drawRoundRect(
      color,
      topLeft = Offset(width / 2, width / 2),
      size = Size(size.width - width, size.height - width),
      cornerRadius = CornerRadius(SQUARE_CORNER.toPx() - width / 2),
      style = Stroke(width, pathEffect = dash),
  )
}

/** The full date, then what marks it, and whether it is today. */
@Composable
private fun readAloud(day: MonthDay): String {
  val locale = LocalConfiguration.current.locales[0]
  val marks =
      listOfNotNull(
          fullDate(day.date, locale),
          if (day.sharkWeek) stringResource(R.string.history_day_shark_week) else null,
          day.flow?.let { flowLabel(it) },
          if (day.logged) stringResource(R.string.history_day_logged) else null,
          if (day.guess) stringResource(R.string.history_day_guess) else null,
          if (day.today) stringResource(R.string.history_day_today) else null,
      )
  // Listed as the language of the words does: with commas in English. The date is in the phone's.
  val words = LocalContext.current.wordsLocale()
  return ListFormatter.getInstance(words, ListFormatter.Type.UNITS, ListFormatter.Width.SHORT)
      .format(marks)
}

@Composable
private fun MonthLegend() {
  val muted = MaterialTheme.colorScheme.onSurfaceVariant
  val style = MaterialTheme.typography.bodyMedium
  Column(Modifier.padding(start = CARD_PADDING, top = 10.dp, end = CARD_PADDING)) {
    Text(stringResource(R.string.history_key), color = muted, style = style)
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      val shades = LocalFlowColors.current
      for (level in FlowLevel.entries) {
        // "none" has no shade, and so no place here.
        val shade = shades[level] ?: continue
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          // Colour only: nothing for a screen reader, which reads the word.
          Box(Modifier.size(14.dp).background(shade.container, RoundedCornerShape(4.dp)))
          Text(flowLabel(level), color = muted, style = style)
        }
      }
    }
  }
}
