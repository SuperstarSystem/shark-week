package dev.alinanova.tidalwatch.ui.settings

import dev.alinanova.tidalwatch.core.lists.GEAR_SUGGESTIONS
import dev.alinanova.tidalwatch.core.model.ThemeName

/** Made-up Settings for the tests. */
internal object SettingsStates {
  val defaults =
      SettingsState(
          theme = ThemeName.CLASSIC,
          tide = true,
          headsUpDays = 3,
          gear = GEAR_SUGGESTIONS,
          selectedGear = emptySet(),
          version = "0.1.0",
          askingToDelete = false,
      )

  /** Some things picked, one of them the user's own, and the tide off in another theme. */
  val typical =
      defaults.copy(
          gear = GEAR_SUGGESTIONS + "heat pad",
          selectedGear = setOf("binder", "pads", "heat pad"),
      )
}
