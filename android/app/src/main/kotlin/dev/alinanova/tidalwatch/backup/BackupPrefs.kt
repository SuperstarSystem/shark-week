package dev.alinanova.tidalwatch.backup

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive

internal const val BACKUP_PREFS_FILE_NAME = "auto-backup.json"

/**
 * The folder of the automatic backups and what was last written there. [folder] is its address, or
 * null when they are off. [mark] stands for the contents of the last file, see `backupMark`.
 * [begun] is the day of a write that was started and has not finished. [since] is the first day a
 * backup was written since the folder was chosen: older files are not this choice's to remove, as
 * they may be all that is left of an earlier install. [rewrite] is not in the file. The store
 * writes only a value that differs from the one it has, and a damaged file reads as empty, so
 * clearing counts it up to write over the old bytes.
 */
internal data class KeptFolder(
    val folder: String? = null,
    val name: String = "",
    val lastOn: LocalDate? = null,
    val mark: String = "",
    val begun: LocalDate? = null,
    val since: LocalDate? = null,
    val rewrite: Int = 0,
) {
  /** Says nothing of the folder. */
  override fun toString() = "KeptFolder"
}

/**
 * A small file in the no-backup folder: a permission for a folder does not move to another phone.
 * The file is opened when it is first used, and is in use until [scope] has ended. A change is on
 * the disk when its function returns.
 */
internal class BackupPrefs(context: Context, scope: CoroutineScope) {
  private val app = context.applicationContext
  private val store =
      DataStoreFactory.create(serializer = BackupPrefsSerializer, scope = scope) {
        File(app.noBackupFilesDir, BACKUP_PREFS_FILE_NAME)
      }

  val kept: Flow<KeptFolder> = store.data

  /**
   * Backups go to [folder] from now on, and nothing has been written there yet. An unfinished write
   * and the first day written are remembered only if the folder is the same.
   */
  suspend fun choose(folder: String, name: String) {
    store.updateData {
      val begun = it.begun.takeIf { _ -> it.folder == folder }
      val since = it.since.takeIf { _ -> it.folder == folder }
      KeptFolder(folder, name, begun = begun, since = since, rewrite = it.rewrite + 1)
    }
  }

  /** Marks a write of [day] as begun; false when it is no longer wanted. */
  suspend fun begin(folder: String, day: LocalDate): Boolean =
      whileWanted(folder) { it.copy(begun = day) }

  /** Records the write of [day] as done; false when it is no longer wanted. */
  suspend fun record(folder: String, day: LocalDate, mark: String): Boolean =
      whileWanted(folder) {
        it.copy(lastOn = day, mark = mark, begun = null, since = it.since ?: day)
      }

  /** Forgets the folder. */
  suspend fun clear() {
    store.updateData { KeptFolder(rewrite = it.rewrite + 1) }
  }

  /**
   * Changes what is kept, in one step, only if the caller has not been cancelled and [folder] is
   * still the chosen one.
   */
  private suspend fun whileWanted(folder: String, change: (KeptFolder) -> KeptFolder): Boolean {
    val caller = coroutineContext
    var changed = false
    store.updateData {
      changed = caller.isActive && it.folder == folder
      if (changed) change(it) else it
    }
    return changed
  }

  override fun toString() = "BackupPrefs"
}
