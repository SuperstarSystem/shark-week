package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.KeyPress
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.PadKey
import dev.alinanova.tidalwatch.core.lock.PinEntry
import dev.alinanova.tidalwatch.core.lock.keyPress
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MILLIS_PER_SECOND = 1000L

/**
 * A number pad that asks for the PIN there is, on the lock screen and in Settings: the digits typed
 * so far, the check of them and the wait after wrong ones. [verify] answers null for the right PIN,
 * else what to say. [says] is the sentence in the status line, whatever it is about. [changed] is
 * called when something to show has changed outside [press], and [opens] after the right PIN.
 */
internal class PinPad(
    private val keeper: LockKeeper,
    private val verify: suspend (PinEntry) -> LockSentence?,
    private val scope: CoroutineScope,
    private val changed: () -> Unit,
    private val opens: () -> Unit,
) {
  private var entry = PinEntry()

  val typed: Int
    get() = entry.size

  var checking = false
    private set

  var says: LockSentence? = null

  private var countdown: Job? = null

  /** Goes up with each [reset], so that the answer of a check begun before it is dropped. */
  private var resets = 0

  fun press(key: PadKey) {
    if (keeper.record.pin == null) return
    val waiting = keeper.left() > Duration.ZERO
    when (val press = keyPress(entry, key, waiting, checking)) {
      KeyPress.Ignored -> Unit
      is KeyPress.Typed -> {
        entry = press.entry
        says = null
      }
      KeyPress.TooShort -> says = LockSentence.TooShort
      is KeyPress.Check -> check(press.entry)
    }
  }

  fun dropDigits() {
    entry = PinEntry()
  }

  fun reset() {
    resets++
    countdown?.cancel()
    dropDigits()
    checking = false
    says = null
  }

  /** Says how long is left, read from the clock each time, and then that the wait is over. */
  fun countDown() {
    countdown?.cancel()
    if (keeper.left() > Duration.ZERO) {
      countdown = scope.launch { tick() }
    } else if (says is LockSentence.TooManyTries) {
      // The wait ran out while the app was away.
      says = LockSentence.TryAgainNow
    }
  }

  private suspend fun tick() {
    var left = keeper.left()
    while (left > Duration.ZERO) {
      says = LockSentence.TooManyTries(left.inWholeSecondsUp())
      changed()
      val part = left.inWholeMilliseconds % MILLIS_PER_SECOND
      delay(if (part > 0) part else MILLIS_PER_SECOND)
      left = keeper.left()
    }
    says = LockSentence.TryAgainNow
    changed()
    keeper.alone { keeper.settle() }
  }

  private fun check(typedPin: PinEntry) {
    val before = resets
    checking = true
    says = null
    scope.launch {
      val refused = verify(typedPin)
      if (before != resets) return@launch
      checking = false
      dropDigits()
      says = refused
      if (refused == null) opens() else countDown()
      changed()
    }
  }
}
