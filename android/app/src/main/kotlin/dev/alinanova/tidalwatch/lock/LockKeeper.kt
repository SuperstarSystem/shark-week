package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.Tries
import kotlin.time.Duration
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The record of a phone that has nothing set. */
private val NOTHING = LockRecord(pin = null, biometric = false, hide = false, tries = Tries())

/**
 * What is stored of the lock, as it is now, and the only way to change it. [changed] is called
 * after every change. [alone] keeps one change, or one check of the PIN, from crossing another; the
 * functions that say so are called inside it.
 */
internal class LockKeeper(
    private val store: LockStore,
    val clock: () -> Moment,
    private val mark: LockMark,
    private val changed: () -> Unit,
) {
  private val mutex = Mutex()

  @Volatile
  var record = NOTHING
    private set

  /** False when there is a file that cannot be read. */
  @Volatile
  var readable = true
    private set

  /** How often the lock has been removed. */
  @Volatile
  var removals = 0
    private set

  /**
   * True when the phone's own backup brought the app back without its lock: there is no file but
   * the mark, so the phone's screen lock is asked for.
   */
  @Volatile
  var asksScreenLock = false
    private set

  /** Whether the app has to be locked. */
  val lockOn: Boolean
    get() = !readable || record.on || asksScreenLock

  suspend fun <R> alone(block: suspend () -> R): R = mutex.withLock { block() }

  /** Whatever goes wrong here, the answer is that the file cannot be read. */
  suspend fun read() = alone {
    val stored = orElse(StoredLock.Unreadable) { store.read() }
    record = (stored as? StoredLock.Holds)?.record ?: NOTHING
    readable = stored != StoredLock.Unreadable
    asksScreenLock = false
    when (stored) {
      // Also for a mark that could not be written, and a lock set before there was one.
      is StoredLock.Holds -> if (record.on) mark.set() else mark.clear()
      StoredLock.Absent -> asksScreenLock = mark.cameBackAlone()
      StoredLock.Unreadable -> Unit
    }
    changed()
  }

  /**
   * Inside [alone]. False when [next] could not be written, and then nothing has changed. The mark
   * goes before the file that switches the lock off and comes after the one that sets it, so that a
   * process that ends between leaves no mark without a lock. A mark that fails changes nothing.
   */
  suspend fun write(next: LockRecord): Boolean {
    // A file that cannot be read is not written over: it may hold a lock.
    if (!readable) return false
    if (!next.on) mark.clear()
    val written = attempt { store.write(next) }
    if (written) record = next
    // Also when the file could not be written, and the lock that was there stands.
    if (record.on) mark.set()
    if (written) changed()
    return written
  }

  /**
   * Inside [alone]. A wait that cannot be counted from where it began is counted from now, and one
   * that is over is dropped, so that no restart of the phone brings it back.
   */
  suspend fun settle() {
    if (record.pin == null) return
    val now = clock()
    val tries = record.tries.startedAgainAt(now)
    val settled = if (tries.leftAt(now) > Duration.ZERO) tries else tries.copy(wait = null)
    if (settled != record.tries) write(record.copy(tries = settled))
  }

  /** What is left of the wait after wrong tries. */
  fun left(): Duration = record.tries.leftAt(clock())

  /** A right PIN, or a fingerprint or face that was proven, clears the wrong tries. */
  suspend fun clearTries() = alone { keep(record.copy(tries = Tries())) }

  /** For a phone with no screen lock. */
  suspend fun switchBiometricOff() = alone { keep(record.copy(biometric = false)) }

  /**
   * Ends the asking after a restore: the screen lock was [given], or there is none any more, which
   * the user is told. The app stays open also when the mark cannot be removed, and then asks again
   * at its next start.
   */
  suspend fun stopAsking(given: Boolean) = alone {
    if (asksScreenLock) {
      asksScreenLock = false
      if (given) mark.clear() else mark.tell()
      changed()
    }
  }

  /** Inside [alone]. What has happened counts even when it cannot be written. */
  private suspend fun keep(next: LockRecord) {
    if (next != record && !write(next)) {
      record = next
      changed()
    }
  }

  /**
   * Removes the file, then what [keys] removes, and then forgets the record: all in one take, so
   * that no write gets between. A failure throws, and then the record stays.
   */
  suspend fun remove(keys: suspend () -> Unit) = alone {
    store.delete()
    keys()
    record = NOTHING
    readable = true
    asksScreenLock = false
    removals++
    changed()
  }
}
