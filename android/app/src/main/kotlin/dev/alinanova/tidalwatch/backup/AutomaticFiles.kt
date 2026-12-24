package dev.alinanova.tidalwatch.backup

import android.net.Uri
import androidx.core.net.toUri
import dev.alinanova.tidalwatch.core.backup.AUTO_BACKUP_KEEP
import dev.alinanova.tidalwatch.core.backup.BackupRead
import dev.alinanova.tidalwatch.core.backup.autoBackupDate
import dev.alinanova.tidalwatch.core.backup.autoBackupFileName
import dev.alinanova.tidalwatch.core.backup.readBackup
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

// What the automatic backups do with the files of their folder. They write over and remove only
// files that have an automatic backup's name.

/**
 * [listed] without the file of [day], whose write did not finish, if it is not a whole backup. That
 * file is removed, so that it is never counted among those that are kept. The text is read in
 * [compute].
 */
internal suspend fun BackupFiles.withoutHalfFile(
    listed: List<FolderDocument>,
    day: LocalDate,
    compute: CoroutineContext,
): List<FolderDocument> {
  val half = listed.filter {
    it.name == autoBackupFileName(day) && isNoBackup(it.document, compute)
  }
  half.forEach { delete(it.document) }
  return listed - half.toSet()
}

/**
 * Removes the half file of the write that [kept] still marks as begun, as the next backup would.
 */
internal suspend fun BackupFiles.removeHalfFile(kept: KeptFolder, compute: CoroutineContext) {
  val folder = kept.folder ?: return
  val begun = kept.begun ?: return
  val tree = folder.toUri()
  list(tree)?.let { withoutHalfFile(it, begun, compute) }
}

/**
 * Whether [document] is clearly not a whole backup. One that cannot be read, or is too big to be,
 * may be one. The text is read in [compute].
 */
internal suspend fun BackupFiles.isNoBackup(document: Uri, compute: CoroutineContext): Boolean {
  val read = read(document) as? DocumentRead.Text ?: return false
  return withContext(compute) { readBackup(read.text) == BackupRead.NotABackup }
}

/**
 * Writes [text] into the file [name] of [tree]: the one in [listed], or a new one. Null when that
 * failed, and then no file that was made here is left.
 */
internal suspend fun BackupFiles.writeNamed(
    tree: Uri,
    listed: List<FolderDocument>,
    name: String,
    text: String,
): FolderDocument? {
  var made: FolderDocument? = null
  var written = false
  try {
    val target = listed.firstOrNull { it.name == name } ?: create(tree, name).also { made = it }
    // Under another name it would never be found again.
    written = target?.name == name && write(target.document, text)
    return target.takeIf { written }
  } finally {
    if (!written && !givenUp()) {
      made?.let { withContext(NonCancellable) { delete(it.document) } }
    }
  }
}

/**
 * Removes all but the newest automatic backups in [listed] that are dated [since] or later;
 * [written], of [day], is one that stays. A file dated after [day] was written while the clock ran
 * ahead: it counts as older than all others, so that it takes no newer one's place.
 */
internal suspend fun BackupFiles.removeOld(
    listed: List<FolderDocument>,
    written: FolderDocument,
    day: LocalDate,
    since: LocalDate,
) {
  listed
      .filter { it.name != written.name }
      .mapNotNull { file -> autoBackupDate(file.name)?.let { it to file } }
      .filter { it.first >= since }
      .sortedWith(
          compareBy<Pair<LocalDate, FolderDocument>> { it.first > day }
              .thenByDescending { it.first }
      )
      // The one just written is among those kept.
      .drop(AUTO_BACKUP_KEEP - 1)
      .forEach { delete(it.second.document) }
}
