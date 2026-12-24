package dev.alinanova.tidalwatch.ui.settings

import android.content.Context
import dev.alinanova.tidalwatch.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The words of the "App lock" card and its sheet. The prototype has no card like it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class AppLockStringsTest {
  private val words: Context = RuntimeEnvironment.getApplication()

  private fun check(vararg expected: Pair<Int, String>) =
      assertEquals(expected.map { it.second }, expected.map { words.getString(it.first) })

  @Test
  fun `the card`() =
      check(
          R.string.app_lock_title to "App lock",
          R.string.app_lock_pin to "Ask for a PIN when the app opens",
          R.string.button_use_biometric to "Use fingerprint or face",
          R.string.button_change_pin to "Change PIN",
          R.string.app_lock_no_biometric to
              "Add a fingerprint or face in your phone's settings to use this.",
          R.string.app_lock_about to
              "The lock stops people from opening the app on your phone. It does not add " +
                  "encryption of its own.",
          R.string.app_lock_hide to "Hide in recent apps",
          R.string.app_lock_hide_about to
              "The app shows blank in recent apps, and screenshots are blocked.",
          R.string.app_lock_hide_about_locked to
              "With the lock on, the app already shows blank in recent apps. This also blocks " +
                  "screenshots.",
      )

  @Test
  fun `the sheet`() =
      check(
          R.string.app_lock_current_title to "Enter your current PIN",
          R.string.app_lock_current_intro to "It is asked for before the lock is changed.",
          R.string.app_lock_new_title to "Choose a PIN",
          R.string.app_lock_new_intro to "Type 4 to 8 digits, then tap OK.",
          R.string.app_lock_again_title to "Type it again",
          R.string.app_lock_again_intro to "The same digits once more, then tap OK.",
          R.string.lock_new_pins_differ to "Those two did not match. Start again.",
      )
}
