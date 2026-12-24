package dev.alinanova.tidalwatch.lock

/**
 * Whether the app has locked since a file screen was last opened. One for each process, as the
 * lock: after the process was ended it counts from the start of the new one, which has locked if a
 * lock is on. Used on the main thread.
 */
internal class FileScreens {
  private var locks = 0
  private var locksWhenOpened = 0

  val lockedSince: Boolean
    get() = locks != locksWhenOpened

  fun opened() {
    locksWhenOpened = locks
  }

  fun locked() {
    locks++
  }
}
