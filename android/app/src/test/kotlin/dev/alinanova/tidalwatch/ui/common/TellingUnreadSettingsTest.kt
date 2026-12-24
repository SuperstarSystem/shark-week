package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Settings whose file can be made to fail on a read, as one that cannot be read does. */
private class UnreadableSettings(private val inner: FakeSettingsRepository) :
    SettingsRepository by inner {
  val broken = MutableStateFlow(false)
  var updates = 0

  override val settings: Flow<Settings> =
      combine(inner.settings, broken) { settings, fails ->
        if (fails) throw IOException("made up")
        settings
      }

  override suspend fun update(change: (Settings) -> Settings) {
    updates++
    inner.update(change)
  }
}

/** What the screens are given of settings that cannot be read. */
@OptIn(ExperimentalCoroutinesApi::class)
class TellingUnreadSettingsTest {
  private val kept = Settings(theme = ThemeName.KELP, tide = false)
  private val inner = FakeSettingsRepository(kept)
  private val file = UnreadableSettings(inner)
  private val failures = Failures()
  private val saves = MutableStateFlow(0)
  private val seen = mutableListOf<Settings>()

  private fun TestScope.watch() =
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        file.tellingUnread(failures, saves).settings.collect { seen += it }
      }

  @Test
  fun `a file that cannot be read shows the usual settings and says so once`() = runTest {
    watch()
    assertEquals(listOf(kept), seen)

    file.broken.value = true
    assertEquals(Failure.SETTINGS_READ, failures.waiting.value)
    assertEquals(listOf(kept, Settings()), seen)

    failures.said(Failure.SETTINGS_READ)
    saves.value++
    saves.value++
    // Looked at again after each save, and not said again while it goes on failing.
    assertNull(failures.waiting.value)
    assertEquals(listOf(kept, Settings()), seen)
  }

  @Test
  fun `it is read again after the next save, and the settings come back`() = runTest {
    watch()
    file.broken.value = true
    failures.said(Failure.SETTINGS_READ)

    file.broken.value = false
    // Not by itself: there is no loop that tries.
    assertEquals(listOf(kept, Settings()), seen)
    saves.value++
    assertEquals(kept, seen.last())

    file.broken.value = true
    assertEquals(Failure.SETTINGS_READ, failures.waiting.value)
  }

  @Test
  fun `a change is passed on to the store, which is the one to refuse it`() = runTest {
    file.tellingUnread(failures, saves).update { it.copy(tide = true) }

    assertEquals(1, file.updates)
  }
}
