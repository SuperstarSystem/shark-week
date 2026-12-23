package dev.alinanova.tidalwatch.core.backup

/** What marks a file as a backup of this app. The web app's files have no such mark. */
internal const val FORMAT = "tidal-watch-backup"

/** The version of the shape this app writes. */
internal const val VERSION = 2

/** The names of the fields. Where the web app has a name for a thing, it is that name. */
internal object Keys {
  const val FORMAT_MARK = "format"
  const val VERSION_NUMBER = "version"
  const val SAVED_ON = "savedOn"

  // Version 1.
  const val STARTS = "starts"
  const val ENDS = "ends"
  const val LOGS = "logs"

  // Version 2.
  const val SHARK_WEEKS = "sharkWeeks"
  const val DAYS = "days"
  const val START = "start"
  const val END = "end"
  const val DATE = "date"

  // A day, in both.
  const val FLOW = "flow"
  const val SYMPTOMS = "symptoms"
  const val NOTE = "note"

  /** In the settings in version 1, beside them in version 2. */
  const val NOT_START = "notStart"

  const val SETTINGS = "settings"
  const val HEADS_UP = "headsUp"
  const val NOTIFY = "notify"
  const val LAST_NOTIFIED = "lastNotified"
  const val CHECKIN = "checkin"
  const val LAST_CHECKIN = "lastCheckin"
  const val GEAR = "gear"
  const val CUSTOM_GEAR = "customGear"
  const val CUSTOM_SYMPTOMS = "customSymptoms"
  const val MODEL = "model"
  const val INCLUDE_NOTES = "includeNotes"
  const val AUTO_TIPS = "autoTips"
  const val THEME = "theme"
  const val TIDE = "tide"
}
