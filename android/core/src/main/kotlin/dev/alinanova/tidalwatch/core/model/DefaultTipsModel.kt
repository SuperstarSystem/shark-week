package dev.alinanova.tidalwatch.core.model

/**
 * The model that writes the tips until the user picks another. It will age: the current models are
 * listed at https://platform.claude.com/docs/en/models/overview. The app never moves a user to
 * another model by itself, since that could mean a dearer one or other terms for the data; a
 * default that has been retired only means that the user is asked to pick.
 */
const val DEFAULT_TIPS_MODEL: String = "claude-opus-5-5"
