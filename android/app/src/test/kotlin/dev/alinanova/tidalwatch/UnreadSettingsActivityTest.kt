package dev.alinanova.tidalwatch

import androidx.compose.ui.test.performClick
import dev.alinanova.tidalwatch.data.settingsFile
import dev.alinanova.tidalwatch.ui.common.Failure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val SAD = "Your settings could not be read just now."

/** The app when its settings cannot be read: the tabs are there and nothing stops. */
internal class UnreadSettingsActivityTest : LockedAppTest() {
  /** A directory where the file should be: reading it fails, and it is not a damaged file. */
  @Before
  fun settingsThatCannotBeRead() {
    assertTrue(settingsFile(app).mkdirs())
  }

  @Test
  fun `the tabs stay and the usual settings are shown, with the sentence said`() {
    launch()
    // The sentence is said only over a window that has the focus.
    checkNotNull(activity).windowFocusChanged(true)

    waitFor("Home")
    for (name in listOf("Log", "History", "Settings", "Home")) {
      tab(name).performClick()
      waitFor(name)
    }
    tab("Settings").performClick()
    waitFor("App lock")
    waitFor(SAD)
    assertEquals(false, shown("Your logs could not be read"))
    // Nothing was written over what could not be read.
    assertTrue(settingsFile(app).isDirectory)
    assertEquals(null, container.failures.waiting.value?.takeIf { it != Failure.SETTINGS_READ })
  }

  @Test
  fun `a lock that was kept keeps the app locked and hidden in recents`() {
    lock(hide = true)
    launch()

    waitFor(LOCKED)
    assertNothingBehind()
    assertTrue(secure())
    assertTrue(!window().recentsPicture)
    unlock()
    assertTrue(secure())
    assertTrue(settingsFile(app).isDirectory)
  }
}
