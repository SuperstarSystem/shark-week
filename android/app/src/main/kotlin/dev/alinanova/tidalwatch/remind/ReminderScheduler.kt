package dev.alinanova.tidalwatch.remind

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

internal const val REMINDER_WORK_NAME = "reminders"

/** Early afternoon, inside the hours of a check-in even when a run comes some hours late. */
private val AIM = LocalTime.of(13, 0)

private const val HOURS_BETWEEN_RUNS = 24L

/**
 * The one place that schedules the daily job: it exists exactly while phone reminders or check-ins
 * are on.
 *
 * WorkManager counts a period from the last run as it really happened, so a run that Android held
 * back would move every later one, for good. So each run ends by setting the next one to 13:00
 * again ([aimNextRun]).
 *
 * [workManager] is asked only once the settings have been read, as getting it opens its database.
 * With both switches off it is still asked, at the first opening of each process, to take away a
 * job that a change that was cut short left behind. [now] is the phone's date, time and zone.
 */
class ReminderScheduler(
    private val settings: SettingsRepository,
    private val workManager: () -> WorkManager,
    private val now: () -> ZonedDateTime,
    private val scope: CoroutineScope,
) {
  private var watching: Job? = null

  /**
   * Follows the settings from now on. Calling it again does nothing while that works. Settings that
   * cannot be read, or a job that cannot be scheduled or taken away, end the watch, and the next
   * call starts over: a watch that went on would not try an unchanged setting again. Call it from
   * one place at a time.
   */
  fun start() {
    if (watching?.isActive == true) return
    watching = scope.launch {
      quietly {
        settings.settings
            .map { it.remindersOn || it.checkin != CheckinMode.OFF }
            .distinctUntilChanged()
            .collect { wanted -> if (wanted) schedule() else cancel() }
      }
    }
  }

  /** Takes the job away, and returns when that is stored. */
  suspend fun cancel() {
    runInterruptible(Dispatchers.IO) {
      workManager().cancelUniqueWork(REMINDER_WORK_NAME).result.get()
    }
  }

  /**
   * Takes the job away and, with it, WorkManager's record of when it last ran, for "Delete
   * everything".
   */
  suspend fun forget() {
    cancel()
    runInterruptible(Dispatchers.IO) { workManager().pruneWork().result.get() }
  }

  /**
   * Sets the run after the one of the job [id], which is running, to the next 13:00. This updates
   * the job by its id and never enqueues, so a job that was cancelled meanwhile stays cancelled.
   */
  suspend fun aimNextRun(id: UUID) {
    val next = nextAim(now()).toInstant().toEpochMilli()
    val request = daily().setId(id).setNextScheduleTimeOverride(next).build()
    runInterruptible(Dispatchers.IO) { workManager().updateWork(request).get() }
  }

  /** Keeps a job that is there, so that starting the app does not push its next run back. */
  private suspend fun schedule() {
    val time = now()
    val wait = Duration.between(time, nextAim(time)).toMillis()
    val request = daily().setInitialDelay(wait, TimeUnit.MILLISECONDS).build()
    runInterruptible(Dispatchers.IO) {
      workManager()
          .enqueueUniquePeriodicWork(REMINDER_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
          .result
          .get()
    }
  }

  /** No constraints: the check needs no network and no charger. */
  private fun daily(): PeriodicWorkRequest.Builder =
      PeriodicWorkRequestBuilder<ReminderWorker>(HOURS_BETWEEN_RUNS, TimeUnit.HOURS)
}

/** The first 13:00 after [time], on the clock of its zone. */
internal fun nextAim(time: ZonedDateTime): ZonedDateTime {
  val today = time.toLocalDate().atTime(AIM).atZone(time.zone)
  return if (today.isAfter(time)) today
  else time.toLocalDate().plusDays(1).atTime(AIM).atZone(time.zone)
}

/** Drops what [step] fails with; the next start tries again. */
// Nothing may escape into the app's scope, and there is no log to write it to.
private suspend fun quietly(step: suspend () -> Unit) {
  try {
    step()
  } catch (expected: Exception) {
    currentCoroutineContext().ensureActive()
  }
}
