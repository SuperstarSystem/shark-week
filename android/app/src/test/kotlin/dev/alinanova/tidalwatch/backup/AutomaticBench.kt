package dev.alinanova.tidalwatch.backup

import android.content.Context
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.autoBackupFileName
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import java.io.File
import java.time.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import org.robolectric.RuntimeEnvironment

internal val FIRST_DAY: LocalDate = LocalDate.parse("2025-06-10")

/** The name of the automatic backup of the day [after] days past [FIRST_DAY]. */
internal fun auto(after: Long = 0) = autoBackupFileName(FIRST_DAY.plusDays(after))

/**
 * The automatic backups over made-up stores in memory, a real [BackupPrefs] and the fake provider,
 * with a date that the test sets. [cleanUpWait] is long, so that a slow machine is not taken for a
 * provider that never answers; a test about the wait itself gives a short one.
 */
internal class AutomaticBench(cleanUpWait: Duration = 30.seconds) {
  val context: Context = RuntimeEnvironment.getApplication()
  val provider = FakeDocumentsProvider.install()
  val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  val logs = FakeLogRepository()
  val settings = FakeSettingsRepository()
  val writes = Writes(scope)
  val day = MutableStateFlow(FIRST_DAY)
  val prefs = BackupPrefs(context, scope)
  val prefsFile = File(context.noBackupFilesDir, BACKUP_PREFS_FILE_NAME)
  var allowed = true

  /** How often the card said that the store cannot be read. */
  var unreadSaid = 0

  /** What [allowed] becomes once it has been asked this often; -1 for never. */
  var holdsAfter = -1
  private var asked = 0
  val automatic =
      AutomaticBackups(
          BackupFiles(context, Dispatchers.IO),
          prefs,
          UserData(logs, settings),
          writes,
          day,
          scope,
          mayRun = { allowed && asked++ != holdsAfter },
          cleanUpWait = cleanUpWait,
          runLimit = 1.seconds,
          unread = { unreadSaid++ },
      )

  /** Something new to back up: a logged day of its own for [note]. */
  suspend fun log(note: String) {
    val date = FIRST_DAY.minusDays(note.length.toLong())
    logs.saveDay(DayLog(date, FlowLevel.LIGHT, emptyList(), note))
  }

  suspend fun choose() = check(automatic.choose(provider.tree))

  /** The app leaves the screen, and the work that follows ends. */
  suspend fun leave() = automatic.run().join()

  /** The next day, with something new logged, the app leaves the screen. */
  suspend fun nextDay() {
    day.value = day.value.plusDays(1)
    log("new".padEnd(day.value.dayOfYear % 90, '.'))
    leave()
  }

  suspend fun kept() = prefs.kept.first()

  suspend fun card(): BackupCardState = automatic.card.first()

  fun holdsPermission() = context.contentResolver.persistedUriPermissions.map { it.uri }

  suspend fun close() = scope.coroutineContext.job.cancelAndJoin()
}
