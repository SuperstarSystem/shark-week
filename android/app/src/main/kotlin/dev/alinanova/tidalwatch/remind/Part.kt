package dev.alinanova.tidalwatch.remind

/**
 * The two halves of a check, which are also the two kinds of notification: each half has a kind of
 * its own, so that one can be switched off in Android's settings without the other.
 */
enum class Part {
  HEADS_UP,
  CHECK_IN,
}
