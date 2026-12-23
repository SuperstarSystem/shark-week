package dev.alinanova.tidalwatch.data

import androidx.room3.useReaderConnection
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
  private val context = RuntimeEnvironment.getApplication()

  private val weeks =
      listOf(
          SharkWeekEntity(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 4)),
          SharkWeekEntity(LocalDate.of(2025, 12, 31), null),
      )

  @Test
  fun `what was written is there after closing and opening again`() = runBlocking {
    val first = appDatabase(context)
    weeks.forEach { first.sharkWeekDao().upsert(it) }
    first.close()
    assertTrue(context.getDatabasePath(DATABASE_NAME).isFile)

    val second = appDatabase(context)
    try {
      assertEquals(weeks, second.sharkWeekDao().all())
    } finally {
      second.close()
    }
  }

  @Test
  fun `a date is stored as year, month and day`() = runBlocking {
    val database = appDatabase(context)
    try {
      database.sharkWeekDao().upsert(weeks.first())
      val stored = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT start FROM shark_week") {
          it.step()
          it.getText(0)
        }
      }
      assertEquals("2024-02-29", stored)
    } finally {
      database.close()
    }
  }
}
