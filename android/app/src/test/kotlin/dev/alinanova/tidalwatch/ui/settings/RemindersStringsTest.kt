package dev.alinanova.tidalwatch.ui.settings

import android.content.Context
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.CheckinMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The words of the reminders, against index.html: the "Heads-up" card of `renderSettings`,
 * `CHECKINS`, `setNotify` and `setCheckin`. The last one is the app's own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class RemindersStringsTest {
  private val words: Context = RuntimeEnvironment.getApplication()

  private fun check(expected: List<Pair<Int, String>>) =
      assertEquals(expected.map { it.second }, expected.map { words.getString(it.first) })

  @Test
  fun `the card`() =
      check(
          listOf(
              R.string.reminders_toggle to "Phone reminders",
              R.string.reminders_about to
                  "The banner on the Home screen always works. Phone reminders are a bonus and " +
                      "may not always arrive, because the phone decides when apps can check in " +
                      "the background.",
              R.string.check_ins_label to "Check-in reminders",
              R.string.check_ins_choice_off to CheckinMode.OFF.label,
              R.string.check_ins_choice_shark_week to CheckinMode.SHARK.label,
              R.string.check_ins_choice_more to CheckinMode.MORE.label,
              R.string.check_ins_about to
                  "A gentle nudge to note how you feel, never more than once a day and only " +
                      "between 9 and 21. \"Now and then\" means about twice a week outside shark " +
                      "week, so patterns before and after can show up. Phone reminders may not " +
                      "always arrive.",
              R.string.reminders_android_settings to "Notification settings",
          )
      )

  @Test
  fun `the sentences after a change`() =
      assertEquals(
          listOf(
              "Phone reminders are off.",
              "Notifications were not allowed. The banner on Home still works.",
              "Reminders are on. Your phone decides when to check, so they may not always arrive.",
              "Check-ins are off.",
              "Notifications were not allowed, so check-ins are off.",
              "Check-ins are on. Your phone decides when to check, so they may not always arrive.",
          ),
          ReminderSentence.entries.map { words.getString(it.words) },
      )
}
