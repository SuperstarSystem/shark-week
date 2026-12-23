package dev.alinanova.tidalwatch.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import kotlinx.coroutines.Job

/**
 * Cancels [doomed] as the outermost transaction of a write is about to be committed. The commit
 * still happens, so this is a caller that is cancelled as early as can be and still has its change
 * kept. Set [doomed] to arm it.
 */
internal class CancelAfterCommitDriver(private val driver: SQLiteDriver) : SQLiteDriver by driver {
  @Volatile var doomed: Job? = null

  /** How deep in transactions the thread is, counted from the start of a write. */
  private val depth = ThreadLocal.withInitial { 0 }

  override fun open(fileName: String): SQLiteConnection {
    val connection = driver.open(fileName)
    return object : SQLiteConnection by connection {
      override fun prepare(sql: String): SQLiteStatement {
        val statement = connection.prepare(sql)
        val words = sql.trim().uppercase()
        val inWrite = checkNotNull(depth.get()) > 0
        when {
          words.startsWith("BEGIN IMMEDIATE") || inWrite && words.startsWith("BEGIN") ->
              depth.set(checkNotNull(depth.get()) + 1)
          inWrite && (words.startsWith("END") || words.startsWith("COMMIT")) -> {
            depth.set(checkNotNull(depth.get()) - 1)
            if (depth.get() == 0) doomed?.cancel()
          }
        }
        return statement
      }
    }
  }
}
