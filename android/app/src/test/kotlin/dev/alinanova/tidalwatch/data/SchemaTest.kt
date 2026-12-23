package dev.alinanova.tidalwatch.data

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The exported schemas are what a migration test starts from, so they must be readable here. */
@RunWith(RobolectricTestRunner::class)
class SchemaTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  @get:Rule
  val helper =
      MigrationTestHelper(
          instrumentation = instrumentation,
          file = instrumentation.targetContext.getDatabasePath("migration-test.db"),
          driver = AndroidSQLiteDriver(),
          databaseClass = AppDatabase::class,
      )

  @Test
  fun `a database is made from the exported schema of version 1`() = runBlocking {
    helper.createDatabase(1).close()
  }
}
