package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import java.time.LocalDate

/**
 * A field that shows a date, or nothing, and opens the date picker on it when tapped. [start] is
 * where the picker opens when there is no date.
 */
@Composable
internal fun DateField(
    date: LocalDate?,
    days: Days,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    start: LocalDate = date ?: days.last,
) {
  var picking by rememberSaveable { mutableStateOf(false) }
  // The label is part of what is tapped, so that a screen reader says it with the date.
  Column(
      modifier.fillMaxWidth().clickable(role = Role.Button) { picking = true },
      verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (label != null) {
      Text(
          label,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium,
      )
    }
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 50.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      // The last day that may be picked is today, in every field.
      val locale = LocalConfiguration.current.locales[0]
      Text(date?.let { fieldDate(it, days.last, locale) }.orEmpty(), Modifier.weight(1f))
      // So that an empty field looks like something to tap; the field itself says what it is.
      Icon(
          painterResource(R.drawable.ic_calendar),
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
  if (picking) {
    DayPickerDialog(
        initial = date,
        month = days.nearest(start),
        days = days,
        onPick = {
          picking = false
          onPick(it)
        },
        onDismiss = { picking = false },
    )
  }
}

/** Material's date picker in a dialog. It opens on [month], with [initial] selected. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPickerDialog(
    initial: LocalDate?,
    month: LocalDate,
    days: Days,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
  val years = (days.first?.year ?: DatePickerDefaults.YearRange.first)..days.last.year
  val state =
      rememberWeekPickerState(
          selected = initial?.takeIf { it in days }?.let(::pickerMillis),
          month = pickerMillis(month),
          years = years,
          selectable =
              object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    pickerDate(utcTimeMillis) in days

                override fun isSelectableYear(year: Int) = year in years
              },
      )
  val picked = state.selectedDateMillis
  DatePickerDialog(
      onDismissRequest = onDismiss,
      confirmButton = {
        TextButton(
            onClick = { picked?.let { onPick(pickerDate(it)) } },
            enabled = picked != null,
        ) {
          Text(stringResource(R.string.button_ok))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) }
      },
  ) {
    // With a large font the picker is taller than the dialog.
    DatePicker(
        state,
        Modifier.verticalScroll(rememberScrollState()),
        title = {
          Text(
              stringResource(R.string.date_picker_title),
              Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
          )
        },
    )
  }
}

/**
 * Material's `rememberDatePickerState` with the calendar's locale, so that its weeks start where
 * History's do: Material takes the app's locale, without the phone's regional preferences.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberWeekPickerState(
    selected: Long?,
    month: Long,
    years: IntRange,
    selectable: SelectableDates,
): DatePickerState {
  val locale = calendarLocale()
  fun state(day: Long?, shown: Long, mode: DisplayMode) =
      DatePickerState(locale, day, shown, years, mode, selectable)
  return rememberSaveable(
      saver =
          listSaver(
              save = {
                listOf(
                    it.selectedDateMillis,
                    it.displayedMonthMillis,
                    it.displayMode == DisplayMode.Input,
                )
              },
              restore = {
                val mode = if (it[2] as Boolean) DisplayMode.Input else DisplayMode.Picker
                state(it[0] as Long?, it[1] as Long, mode)
              },
          )
  ) {
    state(selected, month, DisplayMode.Picker)
  }
}
