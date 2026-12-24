package dev.alinanova.tidalwatch.lock

/**
 * The mark that a lock was on, which a backup of the phone takes along, and the note for the user
 * that only the mark came back. Each is used inside the keeper's `alone`. A failure changes nothing
 * about the lock, so none of these throws.
 */
internal class LockMark(private val store: LockStore, private val hasScreenLock: () -> Boolean) {
  /** A lock is on, which also leaves nothing to tell of one that did not come back. */
  suspend fun set() {
    attempt { store.mark() }
    attempt { store.dismissNotRestored() }
  }

  /** The lock is off. */
  suspend fun clear() {
    attempt { store.unmark() }
  }

  /**
   * For a start with no lock file. True when the mark is there, so the phone's own backup brought
   * the app back without its lock, and the phone has a screen lock to ask for. With the mark and no
   * screen lock, the user is told instead.
   */
  suspend fun cameBackAlone(): Boolean {
    if (!orElse(false) { store.marked() }) return false
    // Asking is the safe answer when it cannot be told.
    val ask = runCatching(hasScreenLock).getOrDefault(true)
    if (!ask) tell()
    return ask
  }

  /** The note first, so that a process that ends between still has one of the two. */
  suspend fun tell() {
    attempt {
      store.noteNotRestored()
      store.unmark()
    }
  }
}
