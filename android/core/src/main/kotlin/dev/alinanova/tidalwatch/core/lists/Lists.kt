package dev.alinanova.tidalwatch.core.lists

// Copied from the web app character for character; a golden test compares every string.

/**
 * The built-in symptoms, in the order they are offered. These are keys: what is stored, counted,
 * put in backups and sent in the tips summary. They never change with the language. The words shown
 * are :app's resources.
 */
val DEFAULT_SYMPTOMS: List<String> =
    listOf(
        "cramps",
        "bloating",
        "back pain",
        "headache",
        "chest tenderness",
        "tiredness",
        "low mood",
        "irritable",
        "anxious",
        "dysphoria",
        "skin breakouts",
        "cravings",
        "nausea",
        "trouble sleeping",
    )

/** The things the user may wear or use that the app suggests. Keys, as [DEFAULT_SYMPTOMS] are. */
val GEAR_SUGGESTIONS: List<String> =
    listOf(
        "binder",
        "packer",
        "STP",
        "compression top",
        "tape",
        "pads",
        "absorbent underwear",
        "cup",
        "tampons",
    )
