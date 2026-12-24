package dev.alinanova.tidalwatch.backup

import android.net.Uri
import androidx.core.net.toUri
import dev.alinanova.tidalwatch.core.backup.AUTO_BACKUP_KEEP
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.autoBackupFileName
import dev.alinanova.tidalwatch.core.backup.backupMark
import dev.alinanova.tidalwatch.core.backup.writeBackup
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.tips.await
import dev.alinanova.tidalwatch.tips.failureOf
import dev.alinanova.tidalwatch.ui.common.Writes
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val READ_AGAIN = 1.seconds

/** The longest that a folder is waited for, before it is forgotten, to take a half file away. */
private val CLEAN_UP_WAIT = 5.seconds

/**
 * The backups the app writes by itself into a folder the user chose: at most one a day, the newest
 * [AUTO_BACKUP_KEEP] kept. A write works in [scope] and outside the queue of saves, so that a slow
 * or hanging provider holds up nothing. [mayRun] is asked before the data is read, again after it,
 * as that read may be what changes the answer, and before old backups are removed.
 */
internal class AutomaticBackups(
    private val files: BackupFiles,
    private val prefs: BackupPrefs,
    private val data: UserData,
    private val writes: Writes,
    private val today: Flow<LocalDate>,
    private val scope: CoroutineScope,
    private val compute: CoroutineContext = Dispatchers.Default,
    private val mayRun: suspend () -> Boolean = { true },
    private val cleanUpWait: Duration = CLEAN_UP_WAIT,
) {
  private var running: Job? = null

  /** The folder that could not be reached when it was last looked at. */
  private val gone = MutableStateFlow<String?>(null)

  /** What the card shows. */
  val card: Flow<BackupCardState> =
      combine(
              // A file that cannot be read shows as off, and is looked at again.
              prefs.kept.retryWhen { _, _ ->
                emit(KeptFolder())
                delay(READ_AGAIN)
                true
              },
              gone,
          ) { kept, gone ->
            when (kept.folder) {
              null -> BackupCardState.Off
              gone -> BackupCardState.FolderGone
              else -> BackupCardState.On(kept.name, kept.lastOn)
            }
          }
          .distinctUntilChanged()

  /**
   * Writes today's backup if one is due. Only one runs at a time: while one has not ended, its job
   * is given back and no other starts.
   */
  @Synchronized
  fun run(): Job =
      running?.takeUnless { it.isCompleted }
          ?: scope
              .launch {
                var chosen: String? = null
                failureOf { chosen = prefs.kept.first().folder }
                val folder = chosen ?: return@launch
                // A write that fails records nothing, so the next one tries again.
                failureOf { write(folder) }
                lookAtFolder()
              }
              .also { running = it }

  /** Stops a write under way, which then records nothing. It does not wait. */
  @Synchronized
  fun cancel() {
    running?.cancel()
  }

  /** Looks whether the chosen folder still answers. The choice stays whatever it finds. */
  suspend fun lookAtFolder() {
    failureOf {
      val folder = prefs.kept.first().folder ?: return@failureOf
      val tree = folder.toUri()
      val reached = files.isKept(tree) && files.folderName(tree) != null && files.list(tree) != null
      gone.update { if (reached) null else folder }
    }
  }

  /**
   * Backups go to [tree] from now on; false, with the choice as before, when it cannot be used. A
   * half file in the folder before is removed, if that is another one.
   */
  suspend fun choose(tree: Uri): Boolean {
    if (!files.keep(tree)) return false
    var chosen = false
    failureOf {
      val old = prefs.kept.first().folder
      val name = files.folderName(tree)
      if (name != null) {
        // The day of an unfinished write is remembered only for the same folder.
        if (old == tree.toString()) cancel() else stopAndRemoveHalfFile()
        prefs.choose(tree.toString(), name)
        chosen = true
        gone.value = null
        if (old != null && old != tree.toString()) files.release(old.toUri())
      } else if (old != tree.toString()) {
        files.release(tree)
      }
    }
    return chosen
  }

  /** "Turn off". The backup files stay where they are, save a half one. */
  suspend fun turnOff() {
    stopAndRemoveHalfFile()
    failureOf {
      val old = prefs.kept.first().folder
      prefs.clear()
      old?.let { files.release(it.toUri()) }
    }
  }

  /**
   * For "Delete everything": stops a write and removes a half file, which needs the permission,
   * then gives the permission back and forgets the folder. The backup files stay. It throws when
   * the folder could not be forgotten.
   */
  suspend fun forget() {
    // Cancelled once more: one may have started since the delete began, and it waits in the queue
    // behind this step.
    stopAndRemoveHalfFile()
    files.releaseAll()
    prefs.clear()
  }

  /**
   * Stops a write under way, lets it clean up, and then removes the half file of a write that was
   * cut short, as the folder and the day of that write are about to be forgotten. It waits no
   * longer than [cleanUpWait]: a provider may never answer, and a call to it cannot be stopped.
   */
  private suspend fun stopAndRemoveHalfFile() {
    val job = synchronized(this) { running }
    job?.cancel()
    val tidied = scope.launch {
      job?.join()
      failureOf { removeHalfFile() }
    }
    if (withTimeoutOrNull(cleanUpWait) { tidied.join() } == null) tidied.cancel()
  }

  /** As the next backup would, but of whatever day the unfinished write was. */
  private suspend fun removeHalfFile() {
    val kept = prefs.kept.first()
    val folder = kept.folder ?: return
    val begun = kept.begun ?: return
    val tree = folder.toUri()
    files.list(tree)?.let { files.withoutHalfFile(it, begun, compute) }
  }

  private suspend fun write(folder: String) {
    val due = due(folder) ?: return
    val tree = folder.toUri()
    if (files.isKept(tree)) files.list(tree)?.let { writeInto(tree, it, due) }
  }

  /** What there is to write into [folder] today, or null when nothing is to be done. */
  private suspend fun due(folder: String): Due? {
    if (!mayRun()) return null
    val day = today.first()
    val (kept, read) = writes.await { prefs.kept.first() to data.read() }
    val mark = withContext(compute) { backupMark(read) }
    val wanted = kept.folder == folder && kept.lastOn != day && mark != kept.mark
    return Due(day, mark, kept.begun, kept.since ?: day, read).takeIf { wanted && mayRun() }
  }

  /** Writes [due] into [tree], in which [listed] was found, and then removes the old backups. */
  private suspend fun writeInto(tree: Uri, listed: List<FolderDocument>, due: Due) {
    val folder = tree.toString()
    val unfinished = due.begun?.takeIf { it != due.day }
    val others = unfinished?.let { files.withoutHalfFile(listed, it, compute) } ?: listed
    val name = autoBackupFileName(due.day)
    val todays = others.firstOrNull { it.name == name }
    if (todays != null && !mayReplace(todays, due) || !prefs.begin(folder, due.day)) return
    val text = withContext(compute) { writeBackup(due.data, due.day) }
    val written = files.writeNamed(tree, others, name, text) ?: return
    // An empty history must not push out the backups that hold something.
    val recorded = prefs.record(folder, due.day, due.mark)
    if (recorded && due.data.history.holdsSomething() && mayRun()) {
      files.removeOld(others, written, due.day, due.since)
    }
  }

  /**
   * Whether today's file, [todays], may be written over. An empty history, as after "Delete
   * everything", must not replace a backup that may hold something. A file this install did not
   * begin today may be an earlier install's whole history, so only one that is clearly not a backup
   * is replaced; the next day writes a file of its own.
   */
  private suspend fun mayReplace(todays: FolderDocument, due: Due): Boolean =
      due.data.history.holdsSomething() &&
          (due.begun == due.day || files.isNoBackup(todays.document, compute))
}

/**
 * A backup that is due: of [data] on [day]. [begun] is the day of a write that did not finish, and
 * [since] the first day whose files may be removed.
 */
private class Due(
    val day: LocalDate,
    val mark: String,
    val begun: LocalDate?,
    val since: LocalDate,
    val data: BackupData,
)

private fun History.holdsSomething() = sharkWeeks.isNotEmpty() || logs.isNotEmpty()
