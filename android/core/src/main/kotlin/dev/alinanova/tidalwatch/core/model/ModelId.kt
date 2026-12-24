package dev.alinanova.tidalwatch.core.model

private val MODEL_ID = Regex("[a-z0-9.-]{1,100}")

/**
 * Whether [text] has the shape of a model id: from 1 to 100 lower-case letters, digits, dots and
 * dashes, all of them ASCII. It does not say that such a model exists: a backup or a list may name
 * one that this build has never heard of.
 */
fun isModelId(text: String): Boolean = MODEL_ID.matches(text)
