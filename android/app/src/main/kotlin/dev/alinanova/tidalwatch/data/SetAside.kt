package dev.alinanova.tidalwatch.data

import android.content.Context
import android.database.SQLException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Where a damaged database is kept, in the no-backup folder: one set at most. */
internal const val SET_ASIDE_FOLDER = "set-aside"

/** The set that is being moved. It takes the older one's place only once it is whole. */
internal const val SET_ASIDE_COMING = "set-aside-coming"

/** Empty, and there only while a damaged database is being moved. */
internal const val SET_ASIDE_UNDER_WAY = "set-aside-under-way"

/** Empty, and there until the user has been told and has said so. */
internal const val SET_ASIDE_NOTE = "logs-set-aside"

/** What SQLite keeps beside a database that holds some of it. The database itself is moved last. */
private val PARTS = listOf("-wal", "-journal", "")

/**
 * A damaged database could not be moved out of the way. Nothing of it is deleted, and it is not
 * opened either until the move is done: each open tries again first.
 */
internal class SetAsideFailed(cause: Throwable) :
    SQLException("The damaged database could not be moved", cause)

/**
 * What happens to a database that SQLite cannot read, and what is remembered of that. It is moved
 * into [SET_ASIDE_FOLDER], never deleted, so that a fresh one can take its place. Its files are
 * moved one by one, so a mark is kept while that goes on, and a move that was cut short is finished
 * before the database is opened again. A fresh database therefore never finds the old one's log
 * beside it, which SQLite could replay into it.
 *
 * Make one for each process: [stands] hears only of what was done through the same one.
 */
internal class SetAside(private val database: () -> File, private val noBackup: () -> File) {
  constructor(
      context: Context
  ) : this(
      { context.applicationContext.getDatabasePath(DATABASE_NAME) },
      { context.applicationContext.noBackupFilesDir },
  )

  private val changes = MutableStateFlow(0)

  /** How many moves have been finished while the app ran. */
  @Volatile
  var moves = 0
    private set

  /**
   * A database was found damaged and its move could not even be marked, so only this remembers it.
   * Without that the fresh database's open would meet the damage again at once, over and over.
   */
  private var owed = false

  /** Whether the user is still to be told that the logs were set aside. */
  val stands: Flow<Boolean> =
      changes.map { standsNow() }.distinctUntilChanged().flowOn(Dispatchers.IO)

  fun standsNow(): Boolean = file(SET_ASIDE_NOTE).exists()

  /** The user has been told, or has loaded a backup. */
  @Synchronized
  fun dismiss() {
    Files.deleteIfExists(file(SET_ASIDE_NOTE).toPath())
    changes.update { it + 1 }
  }

  /**
   * Moves the database, which must be closed, out of the way. The note for the user is written
   * first: a process that dies half way must not leave an empty database without a word.
   */
  @Synchronized
  fun now() = moving {
    owed = true
    file(SET_ASIDE_NOTE).createNewFile()
    changes.update { it + 1 }
    // Without the mark, what is there is not part of any move.
    if (!file(SET_ASIDE_UNDER_WAY).exists()) remove(file(SET_ASIDE_COMING))
    file(SET_ASIDE_UNDER_WAY).createNewFile()
    // From here the mark remembers it.
    owed = false
    move()
  }

  /** Finishes a move that was cut short or could not begin, if there is one. */
  @Synchronized
  fun finishCutShort() {
    if (owed) now() else moving { if (file(SET_ASIDE_UNDER_WAY).exists()) move() }
  }

  /**
   * For "Delete everything": removes what was set aside and the note. A database that was still to
   * be moved goes too. It throws when something is left.
   */
  @Synchronized
  fun removeAll() {
    if (owed || file(SET_ASIDE_UNDER_WAY).exists()) {
      (PARTS + "-shm").forEach { Files.deleteIfExists(beside(it).toPath()) }
    }
    remove(file(SET_ASIDE_COMING))
    remove(file(SET_ASIDE_FOLDER))
    Files.deleteIfExists(file(SET_ASIDE_UNDER_WAY).toPath())
    owed = false
    dismiss()
  }

  private fun move() {
    val coming = file(SET_ASIDE_COMING)
    for (part in PARTS) {
      val from = beside(part)
      if (from.exists()) {
        coming.mkdirs()
        Files.move(from.toPath(), File(coming, from.name).toPath(), ATOMIC_MOVE)
      }
    }
    // The newer set replaces the older one whole, so that no set is ever mixed.
    if (coming.exists()) {
      remove(file(SET_ASIDE_FOLDER))
      Files.move(coming.toPath(), file(SET_ASIDE_FOLDER).toPath(), ATOMIC_MOVE)
    }
    // Only an index of the log that was moved.
    Files.deleteIfExists(beside("-shm").toPath())
    // Last, and it must work: a mark left behind would move the fresh database next time.
    Files.delete(file(SET_ASIDE_UNDER_WAY).toPath())
    moves++
  }

  private fun moving(block: () -> Unit) =
      try {
        block()
      } catch (failed: IOException) {
        throw SetAsideFailed(failed)
      }

  private fun remove(folder: File) {
    if (folder.exists() && !folder.deleteRecursively()) throw IOException("Still there")
  }

  private fun file(name: String) = File(noBackup(), name)

  private fun beside(part: String) = File(database().path + part)
}
