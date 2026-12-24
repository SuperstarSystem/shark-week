package dev.alinanova.tidalwatch.ui.settings

import dev.alinanova.tidalwatch.core.model.ThemeName

/** What Settings shows. Values, not sentences: the screen has the words. */
data class SettingsState(
    val theme: ThemeName,
    /** Whether the tide background is on. */
    val tide: Boolean,
    /** 1 to 7. */
    val headsUpDays: Int,
    /** The suggested things to wear or use, then the user's own. */
    val gear: List<String>,
    /** The ones of [gear] that the user wears or uses. */
    val selectedGear: Set<String>,
    /** The installed app's version name. */
    val version: String,
    /** The "Delete everything?" question is open. */
    val askingToDelete: Boolean,
)
