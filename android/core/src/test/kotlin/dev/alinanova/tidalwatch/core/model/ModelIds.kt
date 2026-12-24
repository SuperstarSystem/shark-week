package dev.alinanova.tidalwatch.core.model

/** The ids of the three models that the web app offers. */
val WEB_APP_MODELS = listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5")

/** Ids of a sane shape: the web app's, some this build has never heard of, and the edges. */
val SANE_MODEL_IDS =
    WEB_APP_MODELS + listOf("claude-next-9.1-20301231", "x", "7", "-.", "a".repeat(100))

/** Texts that are not the shape of a model id. */
val BAD_MODEL_IDS =
    listOf(
        "",
        " ",
        "Claude-opus-5-5",
        "CLAUDE",
        "claude opus",
        " claude-opus-5-5",
        "claude-opus-5-5 ",
        "claude-opus-5-5\n",
        "claude/opus",
        "claude_opus",
        "a".repeat(101),
        "clàude",
        "сlaude", // A Cyrillic first letter.
        "claude-５", // A full-width digit.
        "claude-٥", // An Arabic-Indic digit.
    )
