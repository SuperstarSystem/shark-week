package dev.alinanova.tidalwatch.ui.log

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.cutNote
import dev.alinanova.tidalwatch.ui.common.EntryField
import dev.alinanova.tidalwatch.ui.common.FieldLook
import java.time.LocalDate

/** The web app's text area. */
private val NOTE_HEIGHT = 90.dp

/**
 * The text of one day's note field. Each day has its own, so that undo never brings back another
 * day's text. The text is watched itself, as undo does not go through the field's input.
 */
private class NoteText(val day: LocalDate, initial: String) {
  val field = TextFieldState(initial)

  /** The text as it was last sent, or taken from the state: what differs was typed. */
  private var known = initial

  /** Takes over the stored note, which is nothing to undo or to send. */
  fun take(stored: String) {
    if (field.text.contentEquals(stored)) return
    field.setTextAndPlaceCursorAtEnd(stored)
    field.undoState.clearHistory()
    known = stored
  }

  fun report(onEvent: (LogEvent) -> Unit) {
    val typed = field.text.toString()
    if (typed == known) return
    // Undo can bring back a note from before there was a longest one: it is cut as it is kept.
    val now = cutNote(typed)
    if (now != typed) {
      field.setTextAndPlaceCursorAtEnd(now)
      field.undoState.clearHistory()
    }
    known = now
    onEvent(LogEvent.NoteTyped(day, now))
  }
}

/**
 * The note has its own text: what goes out and comes back is too late for a keyboard. It takes the
 * state's note when that changes and nobody is typing here, and starts anew with each day. What is
 * typed is saved however the field is left.
 */
@Composable
internal fun NoteField(
    state: LogState,
    onEvent: (LogEvent) -> Unit,
    onScreen: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
  val latest by rememberUpdatedState(onEvent)
  val shown by rememberUpdatedState(onScreen)
  val note = remember(state.day) { NoteText(state.day, state.note) }
  var seen by remember(note) { mutableStateOf(state.note) }
  var focused by remember { mutableStateOf(false) }
  val leave = { left: NoteText ->
    left.report(latest)
    latest(LogEvent.NoteLeft)
  }
  SideEffect {
    if (state.note != seen) {
      if (!focused) note.take(state.note)
      seen = state.note
    }
  }
  LaunchedEffect(note) {
    snapshotFlow { note.field.text.toString() }.collect { note.report(latest) }
  }
  // The day turning disposes of the old day's text too.
  DisposableEffect(note) {
    shown(state.day)
    onDispose {
      // First, so that the save this makes knows that no line is left to read.
      shown(null)
      leave(note)
    }
  }
  // Not at stop, which comes after the leave animation: too late if the app is ended then.
  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { leave(note) }
  EntryField(
      note.field,
      FieldLook(
          stringResource(R.string.log_note),
          stringResource(R.string.log_note_hint),
          NOTE_HEIGHT,
      ),
      modifier.fillMaxWidth().onFocusChanged {
        if (focused && !it.isFocused) leave(note)
        focused = it.isFocused
      },
      input = NoteLimit,
  )
}
