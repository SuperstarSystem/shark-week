package dev.alinanova.tidalwatch.backup

import android.net.Uri
import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.backup.BackupRead
import dev.alinanova.tidalwatch.core.backup.loadedSettings
import dev.alinanova.tidalwatch.core.backup.readBackup
import dev.alinanova.tidalwatch.core.backup.writeBackup
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.asKept
import dev.alinanova.tidalwatch.tips.Tips
import dev.alinanova.tidalwatch.tips.await
import dev.alinanova.tidalwatch.tips.failureOf
import dev.alinanova.tidalwatch.ui.common.Writes
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Saving what is on the phone to a file the user picked, and loading such a file back. The text of
 * a backup is made and read in [compute], off the screen's thread.
 */
internal class Backups(
    private val files: BackupFiles,
    private val data: UserData,
    private val tips: Tips,
    private val writes: Writes,
    private val today: Flow<LocalDate>,
    private val automatic: AutomaticBackups,
    private val compute: CoroutineContext = Dispatchers.Default,
    private val logsReplaced: suspend () -> Unit = {},
) {
  /** Writes the logs and the settings into [document]; true when they are saved. */
  suspend fun save(document: Uri): Boolean {
    var read: BackupData? = null
    // In the queue, so that every save asked for before this one is in the file. The file is
    // written outside it: a slow provider must hold nothing up.
    failureOf { read = writes.await { data.readToSave() } }
    val kept = read
    if (kept == null) {
      files.removeEmpty(document)
      return false
    }
    val text = withContext(compute) { writeBackup(kept, today.first()) }
    return files.write(document, text)
  }

  /**
   * A place to save that was picked but is not going to be used: its file is removed if it is still
   * empty, as the phone's file screen made it, and left if it holds anything.
   */
  suspend fun dropPlace(document: Uri) = files.removeEmpty(document)

  /** The app left the screen: writes today's automatic backup if one is due. */
  fun automatic(): Job = automatic.run()

  /** What [document] holds, or why it is refused. Nothing on the phone changes. */
  suspend fun look(document: Uri): BackupLooked =
      when (val read = files.read(document)) {
        is DocumentRead.Text -> withContext(compute) { lookedAt(readBackup(read.text)) }
        DocumentRead.TooBig -> BackupLooked.TooBig
        DocumentRead.Unreadable -> BackupLooked.Unreadable
      }

  /**
   * Replaces the logs and the settings with those of [looked]. What belongs to this phone, such as
   * the key, stays.
   *
   * It is one step in the queue of saves, so that no earlier save lands after it, and it runs
   * there, not in its caller: it goes on when the screen that asked is gone.
   */
  suspend fun load(looked: BackupLooked.Holds): BackupLoaded = writes.await {
    // Its data is about to be replaced.
    automatic.cancel()
    // Before the logs change, so that an answer about the old ones is not kept.
    tips.giveUpRequest()
    if (replaceLogs(looked.data.history)) {
      // A failure here does not undo the load.
      failureOf { logsReplaced() }
      replaceTheRest(looked.data)
    } else {
      BackupLoaded.NOTHING_CHANGED
    }
  }

  /**
   * False when the logs are as they were. A replacement can fail after it was kept, so after a
   * failure the logs themselves say which it was.
   */
  private suspend fun replaceLogs(history: History): Boolean {
    if (failureOf { data.logs.replaceAll(history) } == null) return true
    var replaced = false
    failureOf { replaced = data.logs.read() == history.asKept() }
    return replaced
  }

  /**
   * The saved tips and the settings, once the logs are the file's. The tips were about other logs.
   * A failure to remove them is not reported and does not stop the settings: they are not shown
   * again while the app runs, and the removal is tried once more.
   */
  private suspend fun replaceTheRest(file: BackupData): BackupLoaded {
    val tipsGone = tips.forgetKept()
    val failure = failureOf { data.settings.update { loadedSettings(file.settings, it) } }
    if (!tipsGone) tips.forgetKept()
    return if (failure == null) BackupLoaded.EVERYTHING else BackupLoaded.SETTINGS_NOT_LOADED
  }
}

/** Removes the empty file that was made for a backup that is not going to be saved. */
private suspend fun BackupFiles.removeEmpty(document: Uri) {
  val held = read(document)
  if (held is DocumentRead.Text && held.text.isEmpty()) delete(document)
}

private fun lookedAt(read: BackupRead): BackupLooked =
    when (read) {
      is BackupRead.Ok -> BackupLooked.Holds(read.data, read.notes, read.savedOn)
      BackupRead.NotABackup -> BackupLooked.NotABackup
      is BackupRead.TooNew -> BackupLooked.TooNew
    }
