package dev.alinanova.tidalwatch.core.lock

/**
 * What the "App lock" card of Settings shows. A switch is on only once the change is stored. Like
 * [LockState] it never holds a digit.
 */
data class LockCardState(
    val pinOn: Boolean = false,
    val biometricOn: Boolean = false,
    /** The phone has a fingerprint or face that the option can be switched on for. */
    val biometricOffered: Boolean = false,
    val hideOn: Boolean = false,
    /** The open sheet with the number pad, or null. */
    val sheet: LockSheet? = null,
    /** The sentence in the card, or null when there is nothing to say. */
    val says: LockSentence? = null,
)

/** The sheet with the number pad. Only how many digits are [typed] is known, never which. */
sealed interface LockSheet {
  val typed: Int
  /** A check or a change is under way. */
  val busy: Boolean
  val says: LockSentence?

  /** Asks for the PIN there is, before a change; [biometric] when fingerprint or face will do. */
  data class CurrentPin(
      override val typed: Int = 0,
      override val busy: Boolean = false,
      override val says: LockSentence? = null,
      val biometric: Boolean = false,
  ) : LockSheet

  /** Takes a new PIN, and then [again] the same one. */
  data class NewPin(
      val again: Boolean = false,
      override val typed: Int = 0,
      override val busy: Boolean = false,
      override val says: LockSentence? = null,
  ) : LockSheet
}

/** What can be done in the card and its sheet. */
sealed interface LockCardEvent {
  /** The card is drawn anew, not merely again after a rotation: an old sentence goes. */
  data object Arrived : LockCardEvent

  /** The app has come to the front, perhaps from the phone's settings. */
  data object ToFront : LockCardEvent

  data class PinSet(val on: Boolean) : LockCardEvent

  data object ChangePin : LockCardEvent

  data class BiometricSet(val on: Boolean) : LockCardEvent

  data class HideSet(val on: Boolean) : LockCardEvent

  /** A key of the sheet's number pad. */
  data class Key(val key: PadKey) : LockCardEvent

  /** "Use fingerprint or face", in the sheet. */
  data object UseBiometric : LockCardEvent

  /** The sheet was closed, or the card is gone. */
  data object Closed : LockCardEvent
}
