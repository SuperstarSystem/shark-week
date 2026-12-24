package dev.alinanova.tidalwatch.remind

import android.content.Context
import androidx.work.WorkManager
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.words.ReminderTexts
import java.time.ZonedDateTime
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the reminders take from the phone. Tests give their own: a clock, a WorkManager that fails,
 * and something that watches what is shown.
 */
class ReminderSources(
    context: Context,
    val now: () -> ZonedDateTime = ZonedDateTime::now,
    val workManager: () -> WorkManager = { WorkManager.getInstance(context.applicationContext) },
    val showThrough: (Notifier) -> Notifier = { it },
)

/**
 * The parts of the reminders, put together for the app. Building it touches no file.
 *
 * [scope] is the app's own, where the settings are watched and the check on opening runs.
 */
class Reminders(
    context: Context,
    logs: LogRepository,
    settings: SettingsRepository,
    writes: Writes,
    private val scope: CoroutineScope,
    sources: ReminderSources = ReminderSources(context),
) {
  val notifier = AndroidNotifier(context)
  val check =
      ReminderCheck(
          ReminderData(logs, settings),
          sources.showThrough(notifier),
          ReminderTexts(context),
          writes,
          { sources.now().toLocalDateTime() },
          Random::nextDouble,
      )
  val scheduler = ReminderScheduler(settings, sources.workManager, sources.now, scope)

  /**
   * Each time the app comes to the front. It does not wait: the screens are not held back by it. A
   * check-in is for the job alone, as the app is already open here.
   */
  fun onOpened() {
    scheduler.start()
    scope.launch { check.run(setOf(Part.HEADS_UP)) }
  }

  /**
   * The reminders' part of "Delete everything". It must not wait for the queue of saves, where the
   * delete itself runs. What is shown goes first: a WorkManager that fails must not leave it on the
   * lock screen.
   */
  suspend fun delete() {
    notifier.clearAll()
    scheduler.forget()
  }
}
