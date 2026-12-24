package dev.alinanova.tidalwatch.core.backup

/**
 * How loading a backup ended. The logs and the settings are kept apart, so one can be replaced and
 * the other not; nothing is rolled back.
 */
enum class BackupLoaded {
  EVERYTHING,
  /** The logs are the file's, the settings are still the phone's. */
  SETTINGS_NOT_LOADED,
  /** The logs could not be replaced, so the settings were not touched either. */
  NOTHING_CHANGED,
}
