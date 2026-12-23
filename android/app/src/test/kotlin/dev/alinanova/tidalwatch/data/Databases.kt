package dev.alinanova.tidalwatch.data

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import org.robolectric.RuntimeEnvironment

/** Runs [block] on the app's database file, opened new and closed after. */
internal suspend fun <T> withDatabase(block: suspend (AppDatabase) -> T): T {
  val database = appDatabase(RuntimeEnvironment.getApplication())
  return try {
    block(database)
  } finally {
    database.close()
  }
}

/** The stored text of each row that [sql] selects, column by column, past the converters. */
internal suspend fun AppDatabase.raw(sql: String): List<List<String?>> =
    useReaderConnection { connection ->
      connection.usePrepared(sql) { statement ->
        buildList {
          while (statement.step()) {
            add(
                List(statement.getColumnCount()) {
                  if (statement.isNull(it)) null else statement.getText(it)
                }
            )
          }
        }
      }
    }

internal suspend fun AppDatabase.execute(sql: String) {
  useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } }
}
