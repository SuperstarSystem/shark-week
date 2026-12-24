package dev.alinanova.tidalwatch.ui.log

import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.ui.common.startedQuestion
import java.time.LocalDate

/**
 * The web app's `renderLog`, without the drawing. [typed] is the note being typed, if any, and
 * [asked] the day of the open "did shark week start?", if any.
 */
internal fun logState(
    history: History,
    chosen: Settings,
    days: ShownDays,
    typed: Note?,
    asked: String?,
    resets: Int = 0,
): LogState {
  val log = history.logs[days.shown]
  val draft = typed?.takeIf { it.day == days.shown }
  return LogState(
      day = days.shown,
      today = days.today,
      flow = log?.flow,
      symptoms = DEFAULT_SYMPTOMS + chosen.customSymptoms,
      selected = log?.symptoms.orEmpty().toSet(),
      note = draft?.text ?: log?.note.orEmpty(),
      noteUnkept = draft?.unkept == true,
      noteResets = resets,
      question = asked?.let { startedQuestion(history, LocalDate.parse(it)) },
  )
}
