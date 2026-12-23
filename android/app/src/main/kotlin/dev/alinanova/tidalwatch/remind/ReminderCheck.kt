package dev.alinanova.tidalwatch.remind

import dev.alinanova.tidalwatch.core.lists.CHECKIN_OTHER
import dev.alinanova.tidalwatch.core.lists.CHECKIN_SHARK
import dev.alinanova.tidalwatch.core.lists.HEADS_UP
import dev.alinanova.tidalwatch.core.lists.pick
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.predict.Prediction
import dev.alinanova.tidalwatch.core.predict.predict
import dev.alinanova.tidalwatch.core.remind.Checkin
import dev.alinanova.tidalwatch.core.remind.checkinDue
import dev.alinanova.tidalwatch.core.remind.headsUpDue
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import java.time.LocalDateTime
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

/**
 * Decides on the reminders that are due, shows them and records them. The web app's `runChecks`.
 *
 * A whole check is one block in the [writes] queue, so that it never overlaps another check, a save
 * or "Delete everything": two checks cannot both alert, and one that read before a delete cannot
 * write after it.
 *
 * [now] is the phone's local date and time, and [random] gives a number from 0 up to 1.
 */
class ReminderCheck(
    private val logs: LogRepository,
    private val settings: SettingsRepository,
    private val notifier: Notifier,
    private val writes: Writes,
    private val now: () -> LocalDateTime,
    private val random: () -> Double,
) {
  /**
   * Checks the [parts], and returns when that is done. It also returns, with nothing checked, when
   * the queue is stopped before its turn comes.
   */
  suspend fun run(parts: Set<Part> = Part.entries.toSet()) {
    // Joined, not awaited: the job ends also when the block never runs.
    writes.write { quietly { check(parts) } }.join()
  }

  private suspend fun check(parts: Set<Part>) {
    val read = Read(logs.history.first(), settings.settings.first(), now())
    // In this order, and each on its own: what one fails with must not keep the other from running.
    if (Part.HEADS_UP in parts) quietly { headsUp(read) }
    if (Part.CHECK_IN in parts) quietly { checkIn(read) }
  }

  private suspend fun headsUp(read: Read) {
    val guess = predict(read.history.starts) as? Prediction.Ok ?: return
    if (!headsUpDue(guess, read.history, read.settings, read.time.toLocalDate())) return
    if (notifier.show(Part.HEADS_UP, pick(HEADS_UP, random()))) {
      settings.update { it.copy(lastNotified = guess.next) }
    }
  }

  private suspend fun checkIn(read: Read) {
    val today = read.time.toLocalDate()
    val due = checkinDue(read.history, read.settings, today, read.time.hour, random()) ?: return
    val messages =
        when (due) {
          Checkin.SHARK -> CHECKIN_SHARK
          Checkin.OTHER -> CHECKIN_OTHER
        }
    // A number of its own: the one that allowed a check-in now and then is always a low one.
    if (notifier.show(Part.CHECK_IN, pick(messages, random()))) {
      settings.update { it.copy(lastCheckin = today) }
    }
  }

  /** What one check goes by, read once. */
  private class Read(val history: History, val settings: Settings, val time: LocalDateTime)
}

/** Runs [step] and drops what it fails with; the next check tries again. */
// Nothing may escape into the queue, which would stop the app, and there is no log to write it to.
private suspend fun quietly(step: suspend () -> Unit) {
  try {
    step()
  } catch (expected: Exception) {
    currentCoroutineContext().ensureActive()
  }
}
