package dev.alinanova.tidalwatch.ui.log

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.predict.uncoveredFlowDay
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.KEEP_MILLIS
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.common.addSymptom
import dev.alinanova.tidalwatch.ui.common.afterTap
import dev.alinanova.tidalwatch.ui.common.answerStarted
import dev.alinanova.tidalwatch.ui.common.ownName
import dev.alinanova.tidalwatch.ui.common.readOrNull
import dev.alinanova.tidalwatch.ui.common.startedQuestion
import dev.alinanova.tidalwatch.ui.common.toggleFlow
import dev.alinanova.tidalwatch.ui.common.toggleSymptom
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The picked day. Null follows today, so that nobody logs on yesterday by accident. */
private const val DAY = "log.day"

/** The day the open "did shark week start?" sheet is about. */
private const val ASKED = "log.asked"

/**
 * The settings, and [builtInSymptom]: the key of the built-in symptom that a typed word names in
 * the language of now, or null.
 */
class LogSettings(
    val repository: SettingsRepository,
    val builtInSymptom: (String) -> String?,
)

/** All of it is touched on the main thread only; what runs in [writes] takes its values along. */
class LogViewModel(
    private val logs: LogRepository,
    private val settings: LogSettings,
    today: Flow<LocalDate>,
    private val writes: Writes,
    private val splashes: Splashes,
    private val saved: SavedStateHandle,
    replaced: Flow<Unit> = emptyFlow(),
) : ViewModel() {
  private val note = NoteDraft(viewModelScope, logs, writes, splashes)

  /** The day last shown. */
  private var shown: LocalDate? = null

  init {
    viewModelScope.launch { replaced.collect { note.forget() } }
  }

  private val days =
      combine(today, saved.getStateFlow<String?>(DAY, null)) { now, kept ->
        val picked = kept?.let(LocalDate::parse)
        // Today, or later than it, is not a picked day: it moves on when the day turns.
        if (picked != null && picked >= now) saved[DAY] = null
        ShownDays(now, picked?.takeIf { it < now } ?: now)
      }

  /** Null until both repositories have answered. */
  val state: StateFlow<LogState?> =
      combine(
              logs.history,
              settings.repository.settings,
              days,
              combine(note.typed, note.forgets, ::Pair),
              saved.getStateFlow<String?>(ASKED, null),
          ) { history, chosen, days, (typed, resets), asked ->
            history to logState(history, chosen, days, typed, asked, resets)
          }
          .map { (history, state) ->
            note.stored(history)
            state
          }
          .onEach {
            // Also when the day turns by itself at midnight.
            if (shown != null && shown != it.day) {
              note.saveNow()
              note.dayChanged()
            }
            shown = it.day
            if (it.question == null) closeStaleQuestion()
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

  /** The line under the note can be seen, and is about [day]; null when it cannot. */
  fun noteOnScreen(day: LocalDate?) {
    note.onScreen = day
  }

  /** Shows [date], or today if that is later. */
  fun show(date: LocalDate) {
    note.saveNow()
    saved[DAY] = date.toString()
  }

  fun onEvent(event: LogEvent) {
    when (event) {
      is LogEvent.DayPicked -> show(event.date)
      is LogEvent.FlowTapped -> tapFlow(event)
      is LogEvent.SymptomTapped -> tapSymptom(event)
      is LogEvent.SymptomAdded -> add(event)
      is LogEvent.NoteTyped -> note.type(Note(event.day, event.text))
      LogEvent.NoteLeft -> note.saveNow()
      is LogEvent.StartedAnswered ->
          if (close(event.question.day)) {
            writes.write { logs.answerStarted(event.question, event.start) }
          }
      is LogEvent.SheetClosed -> close(event.question.day)
    }
  }

  override fun onCleared() {
    note.saveNow()
  }

  /** Closes the sheet about [day]. False if it is not the open one, as on a second quick tap. */
  private fun close(day: LocalDate): Boolean {
    val open = saved.get<String>(ASKED) == day.toString()
    if (open) saved[ASKED] = null
    return open
  }

  private fun tapFlow(tap: LogEvent.FlowTapped) {
    writes.write {
      logs.toggleFlow(tap.day, tap.level)
      val history = logs.afterTap(tap.day, splashes)
      if (uncoveredFlowDay(history, tap.day)) {
        // Saves run off the main thread, and saved state is the main thread's.
        viewModelScope.launch {
          if (saved.get<String>(ASKED) == null) saved[ASKED] = tap.day.toString()
        }
      }
    }
  }

  private fun tapSymptom(tap: LogEvent.SymptomTapped) {
    writes.write {
      logs.toggleSymptom(tap.day, tap.name)
      logs.afterTap(tap.day, splashes)
    }
  }

  private fun add(added: LogEvent.SymptomAdded) {
    // A built-in symptom typed by its name is that one, not a second of the user's own.
    val name = settings.builtInSymptom(added.text) ?: ownName(added.text)
    if (name.isEmpty()) return
    writes.write {
      settings.repository.update {
        if (name in DEFAULT_SYMPTOMS || name in it.customSymptoms) it
        else it.copy(customSymptoms = it.customSymptoms + name)
      }
      logs.addSymptom(added.day, name)
      logs.afterTap(added.day, splashes)
    }
  }

  /**
   * Forgets a "did shark week start?" with nothing left to ask, so that it does not come back. The
   * history is read afresh: the state may be a step behind the save that opened the sheet.
   */
  private suspend fun closeStaleQuestion() {
    val asked = saved.get<String>(ASKED) ?: return
    val day = LocalDate.parse(asked)
    val history = logs.readOrNull() ?: return
    if (startedQuestion(history, day) == null) close(day)
  }
}
