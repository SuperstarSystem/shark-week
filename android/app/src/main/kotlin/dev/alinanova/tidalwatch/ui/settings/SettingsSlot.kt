package dev.alinanova.tidalwatch.ui.settings

/** A place on Settings that a later part of the app fills. An empty one draws nothing. */
enum class SettingsSlot {
  /** Inside the "Heads-up" card, under the days. */
  HEADS_UP,
  /** A whole card, after "Things I wear or use". */
  TIPS,
  /** A whole card, before "Your data". */
  APP_LOCK,
  /** Inside the "Your data" card, above "Delete everything". */
  YOUR_DATA,
}
