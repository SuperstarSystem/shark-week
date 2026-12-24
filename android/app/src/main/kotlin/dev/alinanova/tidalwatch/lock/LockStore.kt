package dev.alinanova.tidalwatch.lock

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

internal const val LOCK_FILE_NAME = "app-lock"
internal const val LOCK_TEMPORARY_FILE_NAME = "$LOCK_FILE_NAME.new"

/**
 * Empty, and there while a lock is on. It is the one thing of the lock that a backup of the phone
 * takes, and says nothing but that there was a lock.
 */
internal const val LOCK_MARK_FILE_NAME = "app-lock-was-on"

/** Empty, and there until the user has been told that the logs came back without the lock. */
internal const val LOCK_NOTE_FILE_NAME = "app-lock-not-restored"

/**
 * The lock's file in the no-backup folder, which Android leaves out of backups and device
 * transfers, and two empty files beside it: the mark, which is backed up, and the note for the
 * user, which is not. Nothing is opened until the store is first used. [replace] moves the newly
 * written file over the old one in one step.
 */
internal class LockStore(
    context: Context,
    private val dispatcher: CoroutineDispatcher,
    private val replace: (from: File, to: File) -> Unit = ::replaceAtomically,
) {
  private val app = context.applicationContext
  private val file by lazy { File(app.noBackupFilesDir, LOCK_FILE_NAME) }
  private val temporary by lazy { File(app.noBackupFilesDir, LOCK_TEMPORARY_FILE_NAME) }
  private val mark by lazy { File(app.filesDir, LOCK_MARK_FILE_NAME) }
  private val note by lazy { File(app.noBackupFilesDir, LOCK_NOTE_FILE_NAME) }
  private val mutex = Mutex()
  private val notes = MutableStateFlow(0)

  /** Whether the user is still to be told that the logs came back without the lock. */
  val notRestored: Flow<Boolean> =
      notes.map { note.exists() }.distinctUntilChanged().flowOn(dispatcher)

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

  /** Removes the file, the mark and the note. With none, does nothing. A failure throws. */
  suspend fun delete(): Unit = locked {
    Files.deleteIfExists(mark.toPath())
    removeNote()
    Files.deleteIfExists(temporary.toPath())
    Files.deleteIfExists(file.toPath())
  }

  suspend fun marked(): Boolean = locked { mark.exists() }

  /** A failure throws, here and in the three below. */
  suspend fun mark(): Unit = locked { mark.createNewFile() }

  suspend fun unmark(): Unit = locked { Files.deleteIfExists(mark.toPath()) }

  suspend fun noteNotRestored(): Unit = locked {
    note.createNewFile()
    notes.update { it + 1 }
  }

  suspend fun dismissNotRestored(): Unit = locked { removeNote() }

  private fun removeNote() {
    if (Files.deleteIfExists(note.toPath())) notes.update { it + 1 }
  }

  override fun toString() = "LockStore"

  private suspend fun <R> locked(block: () -> R): R =
      withContext(dispatcher) { mutex.withLock { block() } }
}

private fun replaceAtomically(from: File, to: File) {
  Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
}
