package dev.alinanova.tidalwatch.ui.common

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The web app's limit between two splashes. */
private val QUIET = 5.seconds

/** When the fin splashes. One for the app, so that Home and Log share the limit. */
class Splashes(private val time: TimeSource = TimeSource.Monotonic) {
  private var last: TimeMark? = null
  private val shown = MutableStateFlow(0)

  /** How many splashes there have been. Each new number is one to draw. */
  val count: StateFlow<Int> = shown.asStateFlow()

  /** Splashes, unless the last splash was less than 5 seconds ago. */
  @Synchronized
  fun show() {
    val before = last
    if (before != null && before.elapsedNow() < QUIET) return
    last = time.markNow()
    shown.update { it + 1 }
  }
}
