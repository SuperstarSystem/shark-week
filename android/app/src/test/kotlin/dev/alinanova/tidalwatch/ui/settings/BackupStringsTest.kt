package dev.alinanova.tidalwatch.ui.settings

import android.content.Context
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.plural
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The words of the backups. The buttons, the question's title and intro and the refusal of a file
 * that is no backup are those of index.html; the rest is the app's own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class BackupStringsTest {
  private val words: Context = RuntimeEnvironment.getApplication()

  private fun check(vararg expected: Pair<Int, String>) =
      assertEquals(expected.map { it.second }, expected.map { words.getString(it.first) })

  private fun check(plural: Int, one: String, several: String) =
      assertEquals(
          listOf(one, several),
          listOf(1, 2).map { words.plural(plural, it, it) },
      )

  @Test
  fun `the buttons and the question`() =
      check(
          R.string.button_save_backup to "Save a backup",
          R.string.button_load_backup to "Load a backup",
          R.string.ask_load_title to "Load this backup?",
          R.string.ask_load_intro to "It replaces what is on this phone now.",
          R.string.button_cancel to "Cancel",
          R.string.button_load_it to "Load it",
          R.string.button_ok to "OK",
      )

  @Test
  fun `automatic backups`() {
    check(
        R.string.backup_auto_title to "Automatic backups",
        R.string.backup_auto_about to
            "The folder can be anywhere your phone can reach. A backup holds your logs and notes, " +
                "so pick a place you trust.",
        R.string.backup_auto_off to "Off",
        R.string.backup_none_yet to "No backup yet.",
        R.string.backup_folder_gone to
            "The backup folder can no longer be reached. Choose it again.",
        R.string.backup_folder_refused to "That folder cannot be used. Choose another one.",
        R.string.button_choose_folder to "Choose folder",
        R.string.button_turn_off_backups to "Turn off",
    )
    assertEquals("Last backup: today", words.getString(R.string.backup_last_on, "today"))
    check(
        R.plurals.backup_auto_kept,
        "After changes, at most once a day. Only the last 1 is kept.",
        "After changes, at most once a day. The last 2 are kept.",
    )
  }

  @Test
  fun `what the file holds`() {
    check(R.plurals.backup_shark_weeks, "1 shark week", "2 shark weeks")
    check(R.plurals.backup_logged_days, "1 logged day", "2 logged days")
    assertEquals(
        "It holds 3 shark weeks and 40 logged days.",
        words.getString(R.string.ask_load_holds, "3 shark weeks", "40 logged days"),
    )
    assertEquals("Saved on today.", words.getString(R.string.ask_load_saved_on, "today"))
  }

  @Test
  fun `every refusal`() =
      check(
          R.string.backup_refused_title to "That file did not work",
          R.string.backup_not_a_backup to "It does not look like a Tidal Watch backup.",
          R.string.backup_too_new to
              "This backup is from a newer version of Tidal Watch. Update the app, then load " +
                  "it again.",
          R.string.backup_too_big to "It is too big to load.",
          R.string.backup_unreadable to
              "It could not be opened. Try again, or choose another file.",
      )

  @Test
  fun `the sentences in the card`() =
      check(
          R.string.backup_saved to "Backup saved.",
          R.string.backup_save_failed to "That backup could not be saved.",
          R.string.backup_loaded to "Backup loaded.",
          R.string.backup_settings_not_loaded to
              "Your logs were loaded, but your settings could not be.",
          R.string.backup_nothing_changed to
              "That backup could not be loaded. Nothing was changed.",
      )

  @Test
  fun `every kind of note, for one and for several`() {
    check(
        R.plurals.backup_bad_starts,
        "1 shark week could not be read and was left out.",
        "2 shark weeks could not be read and were left out.",
    )
    check(
        R.plurals.backup_bad_days,
        "1 day could not be read and was left out.",
        "2 days could not be read and were left out.",
    )
    check(
        R.plurals.backup_bad_ends,
        "The end of 1 shark week could not be read and was left out.",
        "The ends of 2 shark weeks could not be read and were left out.",
    )
    check(
        R.plurals.backup_unknown_flows,
        "The flow of 1 day could not be read and was left out.",
        "The flow of 2 days could not be read and was left out.",
    )
    check(
        R.plurals.backup_double_starts,
        "1 shark week was in the file more than once. Only the last entry was kept.",
        "2 shark weeks were in the file more than once. Only the last entry for each was kept.",
    )
    check(
        R.plurals.backup_double_days,
        "1 day was in the file more than once. Only the last entry was kept.",
        "2 days were in the file more than once. Only the last entry for each was kept.",
    )
    check(
        R.plurals.backup_bad_symptoms,
        "Some symptoms of 1 day could not be read and were left out.",
        "Some symptoms of 2 days could not be read and were left out.",
    )
    check(
        R.plurals.backup_bad_notes,
        "The note of 1 day could not be read and was left out.",
        "The notes of 2 days could not be read and were left out.",
    )
    check(
        R.plurals.backup_bad_not_starts,
        "1 answer that a day did not start a shark week could not be read and was left out.",
        "2 answers that a day did not start a shark week could not be read and were left out.",
    )
    check(
        R.plurals.backup_long_notes,
        "1 note was longer than the app keeps and was shortened.",
        "2 notes were longer than the app keeps and were shortened.",
    )
    check(
        R.plurals.backup_bad_settings,
        "1 setting could not be read and was set to its usual value.",
        "2 settings could not be read and were set to their usual values.",
    )
  }
}
