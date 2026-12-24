package dev.alinanova.tidalwatch.backup

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Holds a provider's call, once, until [release]: a provider that hangs. */
internal class Latch {
  private val reached = CountDownLatch(1)
  private val released = CountDownLatch(1)

  /** Give it to the provider. Later calls go straight through. */
  fun hold() {
    if (reached.count == 0L) return
    reached.countDown()
    check(released.await(30, TimeUnit.SECONDS)) { "never released" }
  }

  /** Waits until the provider is in the held call. */
  fun awaitReached() = check(reached.await(10, TimeUnit.SECONDS)) { "never reached" }

  fun release() = released.countDown()
}
