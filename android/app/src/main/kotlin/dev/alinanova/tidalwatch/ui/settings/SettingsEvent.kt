package dev.alinanova.tidalwatch.ui.settings

import dev.alinanova.tidalwatch.core.model.ThemeName

/** What the user does on Settings. */
sealed interface SettingsEvent {
  data class ThemeTapped(val theme: ThemeName) : SettingsEvent

  data class TideSet(val on: Boolean) : SettingsEvent

  data class HeadsUpDaysPicked(val days: Int) : SettingsEvent

  /** A thing to wear or use: selected becomes not selected, and back. */
  data class GearTapped(val name: String) : SettingsEvent

  /** "Add" beside the field for a thing of the user's own. */
  data class GearAdded(val text: String) : SettingsEvent

  /** The "Delete everything" button of "Your data". It only asks. */
  data object DeleteTapped : SettingsEvent

  /** "Delete everything" in the question. It counts only while the question is open. */
  data object DeleteConfirmed : SettingsEvent

  /** "Keep it", swiped away or gone back from: nothing is deleted. */
  data object DeleteClosed : SettingsEvent
}
