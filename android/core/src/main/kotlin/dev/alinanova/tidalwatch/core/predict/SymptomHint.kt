package dev.alinanova.tidalwatch.core.predict

/**
 * A symptom often logged [offset] days from a shark week: on [hits] of the [seen] times that had
 * anything logged nearby.
 */
data class SymptomHint(
    val name: String,
    val offset: Int,
    val hits: Int,
    val seen: Int,
)
