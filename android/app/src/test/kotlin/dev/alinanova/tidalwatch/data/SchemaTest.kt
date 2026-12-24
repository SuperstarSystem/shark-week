package dev.alinanova.tidalwatch.data

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The fingerprint of the tables of version 1. If the test that reads it fails, an entity has
 * changed: raise the version of [AppDatabase], add a migration and a test of it, and pin the new
 * version's hash beside this one. Never put a new hash here; a phone already holds these tables.
 */
private const val VERSION_1_HASH = "5a7b75c3976f2160f7697b5aa8e4178d"

private const val READ_HASH = "SELECT identity_hash FROM room_master_table"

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
    helper.createDatabase(1).use { connection ->
      val hash =
          connection.prepare(READ_HASH).use {
            it.step()
            it.getText(0)
          }
      assertEquals(VERSION_1_HASH, hash)
    }
  }

  /**
   * The export is written again on every build, so it alone would follow a changed entity. This
   * asks the compiled classes.
   */
  @Test
  fun `the tables of version 1 have not changed`() = runBlocking {
    withDatabase { assertEquals(listOf(listOf(VERSION_1_HASH)), it.raw(READ_HASH)) }
  }
}
