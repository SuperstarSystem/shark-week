package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockSheet
import dev.alinanova.tidalwatch.core.lock.PadKey
import dev.alinanova.tidalwatch.core.lock.PinEntry
import kotlinx.coroutines.CoroutineScope

/** What the sheet is open for. */
private sealed interface Step {
  /** Asking for the PIN there is, and [then] making the change. */
  class Current(val then: LockChange) : Step

  /** Taking the new PIN twice. [proof] is what was given for it, if anything had to be. */
  class New(val proof: LockProof?) : Step
}

/**
 * The sheet with the pad in Settings: the PIN there is, or a new one twice. [make] is asked for a
 * change once who is there is known, and [changed] is called when something to show has changed
 * outside [press].
 */
internal class CardSheet(
    private val keeper: LockKeeper,
    private val changes: LockChanges,
    scope: CoroutineScope,
    private val changed: () -> Unit,
    private val make: (LockChange, LockProof?) -> Unit,
) {
  private var step: Step? = null

  /** What the right PIN gave. */
  private var proven: LockProof? = null
  private val pin = PinPad(keeper, ::check, scope, changed, ::pinProven)
  private val new = NewPinEntry()

  val isOpen: Boolean
    get() = step != null

  /** The change that waits for the current PIN, or null. */
  val asking: LockChange?
    get() = (step as? Step.Current)?.then

  val checking: Boolean
    get() = pin.checking

  fun askFor(change: LockChange) {
    step = Step.Current(change)
    pin.countDown()
  }

  fun takeNewPin(proof: LockProof?) {
    step = Step.New(proof)
  }

  /** Closes the sheet and drops all that was typed. */
  fun close() {
    pin.reset()
    step = null
    proven = null
    new.clear()
  }

  /**
   * The app has left the screen. The sheet goes when the current PIN, or a fingerprint or face, was
   * given for a new PIN and none is being stored (that is when [busy]): whoever comes back to it
   * must not choose one. So too while that PIN is still being checked. A sheet that nothing was
   * given for stays, and starts from the first entry again.
   */
  fun dropDigits(busy: Boolean) {
    pin.dropDigits()
    val open = step
    val given = open is Step.New && open.proof != null
    val beingGiven = asking == LockChange.NewPin && pin.checking
    when {
      busy -> new.dropTyped()
      given || beingGiven -> close()
      else -> new.clear()
    }
  }

  fun press(key: PadKey, busy: Boolean) {
    when (val open = step) {
      is Step.Current -> if (!busy) pin.press(key)
      is Step.New -> new.press(key, busy)?.let { make(LockChange.SavePin(it), open.proof) }
      null -> Unit
    }
  }

  /** A sentence about another way of proving who is there, for the sheet that asks. */
  fun say(sentence: LockSentence) {
    pin.says = sentence
  }

  fun shown(busy: Boolean): LockSheet? =
      when (step) {
        is Step.Current ->
            LockSheet.CurrentPin(
                pin.typed,
                pin.checking || busy,
                pin.says,
                keeper.record.biometric,
            )
        is Step.New -> new.sheet(busy)
        null -> null
      }

  private suspend fun check(entry: PinEntry): LockSentence? =
      when (val answer = changes.provePin(entry)) {
        is Proving.Proven -> {
          proven = answer.proof
          null
        }
        is Proving.Refused -> answer.says
      }

  private fun pinProven() {
    val change = asking ?: return
    val proof = proven
    close()
    make(change, proof)
  }
}
