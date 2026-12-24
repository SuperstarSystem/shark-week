package dev.alinanova.tidalwatch.lock

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

internal const val LOCK_FILE_NAME = "app-lock"
internal const val LOCK_TEMPORARY_FILE_NAME = "$LOCK_FILE_NAME.new"

/**
 * The lock's one file in the no-backup folder, which Android leaves out of backups and device
 * transfers. Nothing is opened until the store is first used. [replace] moves the newly written
 * file over the old one in one step.
 */
internal class LockStore(
    context: Context,
    private val dispatcher: CoroutineDispatcher,
    private val replace: (from: File, to: File) -> Unit = ::replaceAtomically,
) {
  private val app = context.applicationContext
  private val file by lazy { File(app.noBackupFilesDir, LOCK_FILE_NAME) }
  private val temporary by lazy { File(app.noBackupFilesDir, LOCK_TEMPORARY_FILE_NAME) }
  private val mutex = Mutex()

  // The exceptions are dropped on purpose: there is no log, and one could quote the file.
  suspend fun read(): StoredLock = locked {
    try {
      StoredLock.Holds(LockFormat.read(Files.readAllBytes(file.toPath())))
    } catch (_: NoSuchFileException) {
      StoredLock.Absent
    } catch (_: IOException) {
      StoredLock.Unreadable
    } catch (_: JSONException) {
      StoredLock.Unreadable
    }
  }

  /** Written beside the file and then moved over it: a cut-short write leaves the old record. */
  suspend fun write(record: LockRecord) = locked {
    try {
      FileOutputStream(temporary).use {
        it.write(LockFormat.write(record))
        it.fd.sync()
      }
      replace(temporary, file)
    } finally {
      temporary.delete()
    }
  }

  /** Removes the file. With none, does nothing. A failure throws. */
  suspend fun delete(): Unit = locked {
    Files.deleteIfExists(temporary.toPath())
    Files.deleteIfExists(file.toPath())
  }

  override fun toString() = "LockStore"

  private suspend fun <R> locked(block: () -> R): R =
      withContext(dispatcher) { mutex.withLock { block() } }
}

private fun replaceAtomically(from: File, to: File) {
  Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
}
