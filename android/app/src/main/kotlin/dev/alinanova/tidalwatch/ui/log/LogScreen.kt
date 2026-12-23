package dev.alinanova.tidalwatch.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.ChipRow
import dev.alinanova.tidalwatch.ui.common.DateField
import dev.alinanova.tidalwatch.ui.common.Days
import dev.alinanova.tidalwatch.ui.common.FlowChips
import dev.alinanova.tidalwatch.ui.common.StartedSheet
import dev.alinanova.tidalwatch.ui.common.SymptomChip
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.theme.TidalCard
import java.time.LocalDate

/** The web app's `renderLog`. It draws no background, so that the tide shows behind it. */
@Composable
fun LogScreen(state: LogState, onEvent: (LogEvent) -> Unit, modifier: Modifier = Modifier) {
  Column(
      modifier.fillMaxSize().verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    TidalCard(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
      Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DateField(
            state.day,
            Days(state.today),
            { onEvent(LogEvent.DayPicked(it)) },
            label = stringResource(R.string.log_day),
        )
        FlowSection(state, onEvent)
        Feelings(state, onEvent)
        AddYourOwn(state.day, onEvent)
        NoteField(state, onEvent)
        Text(
            stringResource(R.string.log_saved),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
  state.question?.let { question ->
    StartedSheet(
        question,
        state.today,
        { onEvent(LogEvent.StartedAnswered(question, it)) },
        { onEvent(LogEvent.SheetClosed(question)) },
    )
  }
}

@Composable
private fun FlowSection(state: LogState, onEvent: (LogEvent) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    FieldLabel(stringResource(R.string.log_flow))
    FlowChips(state.flow, { onEvent(LogEvent.FlowTapped(state.day, it)) })
  }
}

@Composable
private fun Feelings(state: LogState, onEvent: (LogEvent) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    FieldLabel(stringResource(R.string.log_feels))
    ChipRow {
      for (name in state.symptoms) {
        SymptomChip(
            name,
            name in state.selected,
            { onEvent(LogEvent.SymptomTapped(state.day, name)) },
        )
      }
    }
  }
}

@Composable
private fun AddYourOwn(day: LocalDate, onEvent: (LogEvent) -> Unit) {
  // Kept through a rotation and the process being ended.
  val typed = rememberTextFieldState()
  val add = {
    // Spaces alone add nothing, and stay where they were typed.
    if (typed.text.isNotBlank()) {
      onEvent(LogEvent.SymptomAdded(day, typed.text.toString()))
      typed.clearText()
    }
  }
  Row(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Bottom,
  ) {
    LogField(
        typed,
        FieldLook(stringResource(R.string.log_add_own), stringResource(R.string.log_add_hint)),
        Modifier.weight(2f),
        onDone = add,
    )
    TidalOutlinedButton(add, Modifier.weight(1f).heightIn(min = FIELD_HEIGHT)) {
      Text(stringResource(R.string.button_add))
    }
  }
}
