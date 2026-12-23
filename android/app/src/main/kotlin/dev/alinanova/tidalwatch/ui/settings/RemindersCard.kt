package dev.alinanova.tidalwatch.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.ChipRow
import dev.alinanova.tidalwatch.ui.common.FieldLabel
import dev.alinanova.tidalwatch.ui.common.SymptomChip
import dev.alinanova.tidalwatch.ui.common.ToggleRow

/**
 * The reminders of the web app's "Heads-up" card, for [SettingsSlot.HEADS_UP]. [onEvent] is true
 * when Android is to be asked for the permission; the answer comes back as an event.
 */
@Composable
fun RemindersCard(
    state: RemindersState,
    onEvent: (RemindersEvent) -> Boolean,
    modifier: Modifier = Modifier,
) {
  // Here, so that the answer finds its way back when the activity is made anew under the question.
  val question =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // The answer never asks again.
        val _ = onEvent(RemindersEvent.PermissionAnswered(it))
      }
  val act = { event: RemindersEvent ->
    if (onEvent(event)) question.launch(Manifest.permission.POST_NOTIFICATIONS)
  }
  // Kept through a rotation, and gone when another tab is opened.
  var arrived by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    if (!arrived) act(RemindersEvent.Arrived)
    arrived = true
  }
  LifecycleResumeEffect(Unit) {
    act(RemindersEvent.ToFront)
    onPauseOrDispose {}
  }
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ToggleRow(
        stringResource(R.string.reminders_toggle),
        state.remindersOn,
        { act(RemindersEvent.RemindersSet(it)) },
    )
    SentenceOrNote(state.remindersSentence, R.string.reminders_about)
    CheckinChoice(state.checkin, { act(RemindersEvent.CheckinPicked(it)) })
    SentenceOrNote(state.checkinSentence, R.string.check_ins_about)
    SettingsRow(
        stringResource(R.string.reminders_android_settings),
        { act(RemindersEvent.NotificationSettingsTapped) },
    )
  }
}

/** A screen reader says the sentence when it takes the note's place. */
@Composable
private fun SentenceOrNote(sentence: ReminderSentence?, note: Int, modifier: Modifier = Modifier) {
  SettingsNote(
      stringResource(sentence?.words ?: note),
      modifier.semantics { liveRegion = LiveRegionMode.Polite },
  )
}

/** One of the three is always selected, so they are read as radio buttons. */
@Composable
private fun CheckinChoice(
    selected: CheckinMode,
    onPick: (CheckinMode) -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FieldLabel(stringResource(R.string.check_ins_label))
    ChipRow(Modifier.selectableGroup()) {
      for (mode in CheckinMode.entries) {
        SymptomChip(
            stringResource(nameOf(mode)),
            mode == selected,
            { onPick(mode) },
            Modifier.semantics { role = Role.RadioButton },
        )
      }
    }
  }
}

/** A row that leads somewhere else, marked as History marks its rows. */
@Composable
private fun SettingsRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Row(
      modifier
          .fillMaxWidth()
          .clickable(role = Role.Button, onClick = onClick)
          .heightIn(min = BUTTON_HEIGHT),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, Modifier.weight(1f))
    Text(
        stringResource(R.string.history_chevron),
        Modifier.clearAndSetSemantics {},
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleLarge,
    )
  }
}

private fun nameOf(mode: CheckinMode) =
    when (mode) {
      CheckinMode.OFF -> R.string.check_ins_choice_off
      CheckinMode.SHARK -> R.string.check_ins_choice_shark_week
      CheckinMode.MORE -> R.string.check_ins_choice_more
    }
