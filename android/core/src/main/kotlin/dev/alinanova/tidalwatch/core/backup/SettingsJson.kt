package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.Settings

/** [settings] as the JSON of a backup's `settings` object, for keeping them outside a backup. */
fun settingsToJson(settings: Settings): String = settingsJson(settings).toString()

/**
 * The settings in [text], read as those of a backup are: a setting that is missing or wrong gets
 * its default and the others are kept. Text that cannot be read at all gives `Settings()`. Nothing
 * in [text] makes this throw, so a damaged file cannot stop the app from starting.
 */
fun settingsFromJson(text: String): Settings =
    parseObject(text)?.let { readSettings(it, Notes()) } ?: Settings()
