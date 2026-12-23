package dev.alinanova.tidalwatch.di

import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val TODAY = LocalDate.parse("2024-03-20")

/** "Delete everything" over the real files. */
@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val container = app.container

  @After fun close() = runBlocking { container.close() }

  private suspend fun fill() {
    container.logs.saveDay(DayLog(TODAY, FlowLevel.LIGHT, listOf("tired"), "a note"))
    container.logs.addStart(TODAY)
    container.settings.update { it.copy(tide = false, gear = listOf("cup")) }
  }

  @Test
  fun `delete everything clears the logs and the settings, then runs each added step`() =
      runBlocking {
        fill()
        val seen = mutableListOf<Pair<History, Settings>>()
        container.onDeleteEverything {
          seen += container.logs.history.first() to container.settings.settings.first()
        }

        assertTrue(container.deleteEverything())

        assertEquals(listOf(History() to Settings()), seen)
      }

  @Test
  fun `a step that fails is told, and the rest is still deleted`() = runBlocking {
    fill()
    var later = 0
    container.onDeleteEverything { throw IOException("disk") }
    container.onDeleteEverything { later++ }

    assertFalse(container.deleteEverything())

    assertEquals(1, later)
    assertEquals(History(), container.logs.history.first())
    assertEquals(Settings(), container.settings.settings.first())
  }

  @Test
  fun `the version name is the installed package's`() {
    val installed = app.packageManager.getPackageInfo(app.packageName, 0).versionName

    assertEquals(installed, container.versionName)
    assertTrue(container.versionName.isNotEmpty())
  }
}
