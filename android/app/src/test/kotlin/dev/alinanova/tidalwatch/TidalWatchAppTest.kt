package dev.alinanova.tidalwatch

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.data.DATABASE_NAME
import dev.alinanova.tidalwatch.data.settingsFile
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The application that Robolectric makes from the manifest, as the phone would. */
@RunWith(RobolectricTestRunner::class)
class TidalWatchAppTest {
  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val database = File(app.dataDir, "databases/$DATABASE_NAME")

  @After fun close() = runBlocking { app.container.close() }

  @Test
  fun `starting the app opens no file`() {
    // Not even the folder: asking Android for the database's path would make it.
    assertFalse(database.parentFile!!.exists())
    assertFalse(settingsFile(app).parentFile!!.exists())
    // The key, the tips and the marker of a delete would be there.
    assertEquals(emptyList<String>(), File(app.dataDir, "no_backup").list().orEmpty().toList())
  }

  @Test
  fun `the container hands out the same instances each time`() {
    assertSame(app.container, app.container)
    assertSame(app.container.logs, app.container.logs)
    assertSame(app.container.settings, app.container.settings)
  }

  @Test
  fun `what is written through the container is read back and reaches both files`() = runBlocking {
    val day = DayLog(LocalDate.parse("2024-02-29"), FlowLevel.LIGHT, listOf("tired"), "a note")

    app.container.logs.saveDay(day)
    app.container.settings.update { it.copy(tide = false) }

    assertEquals(day, app.container.logs.history.first().logs[day.date])
    assertFalse(app.container.settings.settings.first().tide)
    assertTrue(database.isFile)
    assertTrue(settingsFile(app).isFile)
  }
}
