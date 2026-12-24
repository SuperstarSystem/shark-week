package dev.alinanova.tidalwatch.core.lists

import kotlin.math.floor

/**
 * The place in a list of [count] items that [random] falls on, as the web app picks a message.
 * [count] must be above 0, and [random] is from 0 up to but not including 1.
 */
fun pick(count: Int, random: Double): Int = floor(random * count).toInt()
