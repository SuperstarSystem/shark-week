package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.PinEntry
import dev.alinanova.tidalwatch.core.lock.PinHasher
import dev.alinanova.tidalwatch.core.lock.Tries

/** A right PIN, or a fingerprint or face, given for one change. Only [LockChanges] makes one. */
internal class LockProof

/** The answer to asking who is there before a change. */
internal sealed interface Proving {
  class Proven(val proof: LockProof) : Proving

  data class Refused(val says: LockSentence) : Proving
}

/**
 * The changes of the lock that Settings can make, each true when it was made. While a PIN or
 * fingerprint or face is on, a change of either needs a [LockProof], good for one change. Nothing
 * changes while the app is not open.
 */
internal class LockChanges(
    private val keeper: LockKeeper,
    private val door: LockDoor,
    private val hasher: PinHasher,
    private val isOpen: () -> Boolean,
) {
  private var given: LockProof? = null

  suspend fun provePin(entry: PinEntry): Proving =
      door.pin(entry)?.let(Proving::Refused) ?: proven()

  suspend fun proveBiometric(): Proving {
    if (!keeper.record.biometric) return Proving.Refused(LockSentence.PromptFailed)
    return when (door.biometric()) {
      GateAnswer.PROVEN -> proven()
      GateAnswer.NOT_PROVEN -> Proving.Refused(LockSentence.PromptFailed)
      GateAnswer.NO_SCREEN_LOCK -> Proving.Refused(LockSentence.NoScreenLock)
    }
  }

  /**
   * Sets or changes the PIN. Hashing it takes a while, so [wanted] is asked after it, right before
   * the write: a sheet closed meanwhile changes nothing.
   */
  suspend fun setPin(
      entry: PinEntry,
      proof: LockProof?,
      wanted: () -> Boolean = { true },
  ): Boolean {
    val asOf = keeper.removals
    val made =
        if (entry.longEnough && allowed(proof)) orElse(null) { hasher.make(entry.read()) } else null
    return made != null && change(asOf, wanted) { it.copy(pin = made, tries = Tries()) }
  }

  suspend fun removePin(proof: LockProof?): Boolean =
      allowed(proof) && change { it.copy(pin = null, tries = Tries()) }

  /**
   * Switching it on always asks once, so that the key is known to work; [answered] is told what
   * came of asking.
   */
  suspend fun setBiometric(
      on: Boolean,
      proof: LockProof?,
      answered: (GateAnswer) -> Unit = {},
  ): Boolean {
    val asOf = keeper.removals
    return allowed(proof) &&
        (!on || door.biometric().also(answered) == GateAnswer.PROVEN) &&
        change(asOf) { it.copy(biometric = on) }
  }

  suspend fun setHide(on: Boolean): Boolean = isOpen() && change { it.copy(hide = on) }

  /** A proof does not outlast the app being locked. */
  fun dropProof() {
    given = null
  }

  private fun proven() = Proving.Proven(LockProof().also { given = it })

  private fun allowed(proof: LockProof?): Boolean {
    val good = isOpen() && (!keeper.lockOn || (proof != null && proof === given))
    if (good) given = null
    return good
  }

  /**
   * Nothing is written when the lock was removed since the change was asked for, at [asOf]: it
   * would bring the file back, with a PIN whose key is gone.
   */
  private suspend fun change(
      asOf: Int = keeper.removals,
      wanted: () -> Boolean = { true },
      edit: (LockRecord) -> LockRecord,
  ): Boolean = keeper.alone {
    asOf == keeper.removals && isOpen() && wanted() && keeper.write(edit(keeper.record))
  }
}
