package dev.alinanova.tidalwatch.remind

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.alinanova.tidalwatch.TidalWatchApp
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The daily job: finishes a delete that was cut short, checks, and aims the next run. It always
 * reports success, as WorkManager writes what a worker throws to the system log, and the next day's
 * run is the retry.
 *
 * The one exception: while the phone backs the app up or restores it, the process is given
 * Android's plain Application, with nothing to work with. The job then asks to be run again later.
 */
class ReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    val container = (applicationContext as? TidalWatchApp)?.container ?: return Result.retry()
    quietly {
      // First, so that nothing is decided from logs that the user asked to delete.
      container.finishCutShortDelete()
      container.reminders.check.run()
    }
    quietly { container.reminders.scheduler.aimNextRun(id) }
    return Result.success()
  }
}

/** Runs [step] and drops everything it fails with, except being stopped. */
// Nothing may be thrown out of the worker, and there is no log to write it to.
private suspend fun quietly(step: suspend () -> Unit) {
  try {
    step()
  } catch (expected: Throwable) {
    currentCoroutineContext().ensureActive()
  }
}
