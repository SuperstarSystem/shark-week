package dev.alinanova.tidalwatch.data

import android.annotation.SuppressLint
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteConnection

/**
 * The phone's own SQLite, as `AndroidSQLiteDriver` opens it, but a database that SQLite calls
 * corrupt or not a database is set aside. That driver passes no error handler, and Android's
 * default one deletes the file and its log. A busy or locked database, one that cannot be opened, a
 * full disk and a failed read are not damage and are left alone.
 *
 * - Damage found while opening: the files are moved and Android opens a fresh database in their
 *   place. The caller notices nothing.
 * - Damage found later: the database is closed and the files are moved, both inside [onDamaged], so
 *   that its owner can replace it, and the statement that met the damage fails. This connection is
 *   of no more use.
 * - The files cannot be moved: the call fails with [SetAsideFailed] and no fresh database is made.
 *
 * Android tells the handler of damage met by a running statement, but not of damage met while a
 * statement is being prepared, so each call is watched here too. Each connection is set aside once,
 * however many calls meet the damage: a later one would move the fresh database.
 */
internal class SetAsideDriver(
    private val aside: SetAside,
    private val onDamaged: (setAside: () -> Unit) -> Unit = { it() },
) : SQLiteDriver {
  // Room then keeps one connection, which the PRAGMAs of `appDatabase` rely on.
  override val hasConnectionPool: Boolean = true

  // The library's own connection over a platform database. It is marked for the library alone, but
  // it is public, and the library gives no other way to open one with an error handler.
  @SuppressLint("RestrictedApi")
  override fun open(fileName: String): SQLiteConnection {
    aside.finishCutShort()
    val guard = Guard(aside, onDamaged)
    val database =
        SQLiteDatabase.openDatabase(fileName, null, SQLiteDatabase.CREATE_IF_NECESSARY, guard)
    guard.opened()
    return WatchedConnection(AndroidSQLiteConnection(database)) { guard.onCorruption(database) }
  }
}

private class Guard(
    private val aside: SetAside,
    private val onDamaged: (setAside: () -> Unit) -> Unit,
) : DatabaseErrorHandler {
  private var opened = false
  private var done = false

  @Synchronized
  override fun onCorruption(dbObj: SQLiteDatabase) {
    if (done) return
    done = true
    val setAside = {
      // It is not open yet when the damage is met while opening.
      if (dbObj.isOpen) dbObj.close()
      aside.now()
    }
    // While opening, the fresh database takes the damaged one's place under the same caller.
    if (opened) onDamaged(setAside) else setAside()
  }

  /** What was set aside while opening is not the database that is now open. */
  @Synchronized
  fun opened() {
    opened = true
    done = false
  }
}

private class WatchedConnection(
    private val connection: SQLiteConnection,
    private val damaged: () -> Unit,
) : SQLiteConnection by connection {
  override fun prepare(sql: String): SQLiteStatement =
      WatchedStatement(watched(damaged) { connection.prepare(sql) }, damaged)
}

/** The platform prepares a query only when it is first asked about, so those calls are watched. */
private class WatchedStatement(
    private val statement: SQLiteStatement,
    private val damaged: () -> Unit,
) : SQLiteStatement by statement {
  override fun step(): Boolean = watched(damaged) { statement.step() }

  override fun getColumnCount(): Int = watched(damaged) { statement.getColumnCount() }

  override fun getColumnName(index: Int): String =
      watched(damaged) { statement.getColumnName(index) }

  override fun getColumnType(index: Int): Int = watched(damaged) { statement.getColumnType(index) }
}

private inline fun <T> watched(damaged: () -> Unit, call: () -> T): T =
    try {
      call()
    } catch (corrupt: SQLiteDatabaseCorruptException) {
      damaged()
      throw corrupt
    }
