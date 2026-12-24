package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.lock.LockCardEvent
import dev.alinanova.tidalwatch.core.lock.LockCardState
import dev.alinanova.tidalwatch.core.lock.LockSentence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the card needs of the app's lock: whether it is open, and what can be offered. */
internal class CardPhone(val isOpen: () -> Boolean, val canOffer: () -> Boolean)

/**
 * What goes on in the "App lock" card of Settings: who is asked before a change, the sheet with the
 * pad and the sentences. It is kept here and not in the screen, so that a turned phone or Android's
 * question for a fingerprint loses nothing, and so that a [LockProof] never leaves this package.
 * All of it is used on the main thread, which is [scope]'s; only [stored] may be called from
 * anywhere. [changed] is called when the sheet may have opened or closed.
 */
internal class LockCard(
    private val keeper: LockKeeper,
    private val changes: LockChanges,
    private val phone: CardPhone,
    scope: CoroutineScope,
    private val changed: () -> Unit,
) {
  private val shown = MutableStateFlow(LockCardState())
  val state: StateFlow<LockCardState> = shown.asStateFlow()

  private var says: LockSentence? = null
  private val work = OneAtATime(scope, ::publish)
  private val sheet =
      CardSheet(keeper, changes, scope, ::publish) { change, proof ->
        work.run { still -> make(change, proof, still) }
      }

  /** Takes over what is stored now. */
  fun stored() {
    val record = keeper.record
    shown.update {
      it.copy(pinOn = record.pin != null, biometricOn = record.biometric, hideOn = record.hide)
    }
  }

  /** Only the open app has the card; its sheet can be closed at any time. */
  fun onEvent(event: LockCardEvent) {
    if (!phone.isOpen() && event != LockCardEvent.Closed) return
    when (event) {
      LockCardEvent.Arrived,
      LockCardEvent.ToFront -> {
        if (event == LockCardEvent.Arrived) says = null
        val offered = phone.canOffer()
        shown.update { it.copy(biometricOffered = offered) }
      }
      is LockCardEvent.PinSet,
      LockCardEvent.ChangePin,
      is LockCardEvent.BiometricSet -> changeFor(event, keeper.record, phone.canOffer)?.let(::ask)
      is LockCardEvent.HideSet -> if (!work.busy) work.run { changes.setHide(event.on) }
      is LockCardEvent.Key -> sheet.press(event.key, work.busy)
      LockCardEvent.UseBiometric -> useBiometric()
      // A prompt with no sheet goes on: nothing was closed that it belongs to.
      LockCardEvent.Closed -> if (sheet.isOpen) drop()
    }
    publish()
  }

  /** The app is locked: the sheet, its digits, the proof and the sentence all go. */
  fun lock() {
    says = null
    drop()
    publish()
  }

  fun dropDigits() {
    sheet.dropDigits(work.busy)
    publish()
  }

  private fun drop() {
    work.drop()
    sheet.close()
    changes.dropProof()
  }

  /** Asks who is there, in the way the lock that is on allows, and then makes [change]. */
  private fun ask(change: LockChange) {
    if (work.busy || sheet.isOpen) return
    says = null
    val record = keeper.record
    when {
      record.pin != null -> sheet.askFor(change)
      record.biometric ->
          work.run { still ->
            val answer = changes.proveBiometric()
            if (!still()) return@run
            when (answer) {
              is Proving.Proven -> make(change, answer.proof, still)
              // There is no button here that the lock screen's sentence speaks of.
              is Proving.Refused -> says = inCard(answer.says)
            }
          }
      else -> work.run { still -> make(change, proof = null, still) }
    }
  }

  private suspend fun make(change: LockChange, proof: LockProof?, still: () -> Boolean) {
    when (change) {
      LockChange.NewPin -> sheet.takeNewPin(proof)
      is LockChange.SavePin -> {
        val saved = changes.setPin(change.entry, proof, still)
        if (still()) {
          sheet.close()
          if (!saved) says = LockSentence.NotChecked
        }
      }
      LockChange.RemovePin -> changes.removePin(proof)
      is LockChange.Biometric ->
          changes.setBiometric(change.on, proof) { answer ->
            if (still()) says = sentenceFor(answer)
          }
    }
  }

  /** The other way past the current PIN, when both are on. */
  private fun useBiometric() {
    val change = sheet.asking ?: return
    if (work.busy || sheet.checking || !keeper.record.biometric) return
    work.run { still ->
      val answer = changes.proveBiometric()
      if (!still()) return@run
      when (answer) {
        is Proving.Proven -> {
          sheet.close()
          make(change, answer.proof, still)
        }
        is Proving.Refused -> sheet.say(answer.says)
      }
    }
  }

  private fun publish() {
    val open = sheet.shown(work.busy)
    shown.update { it.copy(sheet = open, says = says) }
    changed()
  }
}

/** The change that [event] asks for, or null when what it wants is so already or cannot be. */
private fun changeFor(
    event: LockCardEvent,
    record: LockRecord,
    canOffer: () -> Boolean,
): LockChange? =
    when (event) {
      is LockCardEvent.PinSet ->
          (if (event.on) LockChange.NewPin else LockChange.RemovePin).takeIf {
            event.on != (record.pin != null)
          }
      LockCardEvent.ChangePin -> LockChange.NewPin.takeIf { record.pin != null }
      is LockCardEvent.BiometricSet ->
          LockChange.Biometric(event.on).takeIf {
            event.on != record.biometric && (!event.on || canOffer())
          }
      else -> null
    }

private fun inCard(says: LockSentence): LockSentence =
    if (says == LockSentence.PromptFailed) LockSentence.TryAgainNow else says

private fun sentenceFor(answer: GateAnswer): LockSentence? =
    when (answer) {
      GateAnswer.PROVEN -> null
      GateAnswer.NOT_PROVEN -> LockSentence.TryAgainNow
      GateAnswer.NO_SCREEN_LOCK -> LockSentence.NoScreenLock
    }
