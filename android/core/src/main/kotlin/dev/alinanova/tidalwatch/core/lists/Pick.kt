package dev.alinanova.tidalwatch.core.lists

import kotlin.math.floor

/**
 * The item of [list] that [random] falls on, as the web app picks a message. [list] must not be
 * empty, and [random] is from 0 up to but not including 1.
 */
fun <T> pick(list: List<T>, random: Double): T = list[floor(random * list.size).toInt()]
