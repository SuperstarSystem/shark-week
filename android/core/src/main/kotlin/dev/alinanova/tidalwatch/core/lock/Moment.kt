package dev.alinanova.tidalwatch.core.lock

/**
 * A moment as the phone itself counts it: which start of the phone, and the milliseconds since that
 * start. A changed clock does not move it. It is passed in, as :core reads no clock.
 */
data class Moment(val boot: Int, val millis: Long) {
  /**
   * Whether this can be compared with [earlier]: the same start of the phone, and not before it.
   */
  fun follows(earlier: Moment): Boolean = boot == earlier.boot && millis >= earlier.millis
}
