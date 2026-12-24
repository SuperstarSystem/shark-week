package dev.alinanova.tidalwatch.core.lock

/**
 * What the lock screen shows. It is in :core because the ui package may not import the lock package
 * of :app. It never holds a digit, only how many were [typed].
 */
data class LockState(
    /** A PIN opens the app. */
    val pin: Boolean,
    /** Fingerprint or face opens the app. */
    val biometric: Boolean,
    val typed: Int,
    /** A check is under way. */
    val busy: Boolean,
    /** The sentence in the status line, or null when there is nothing to say. */
    val says: LockSentence?,
    /** The question about starting over that is open, or null. */
    val forgot: ForgotQuestion?,
    /** False when the lock's file cannot be read. */
    val readable: Boolean = true,
    /**
     * The logs came back from a backup of the phone and the lock did not, so the phone's screen
     * lock opens the app.
     */
    val restored: Boolean = false,
)

/**
 * Which sentence the lock says. The words are string resources in :app, so no entry carries any
 * text.
 */
sealed interface LockSentence {
  data object DidNotMatch : LockSentence

  data class TooManyTries(val secondsLeft: Int) : LockSentence

  /** The wait is over. */
  data object TryAgainNow : LockSentence

  data object TooShort : LockSentence

  /** The PIN could not be checked, so it counted as no try. */
  data object NotChecked : LockSentence

  /** Fingerprint or face did not work, or was cancelled. */
  data object PromptFailed : LockSentence

  /** The phone's screen lock is gone, so fingerprint or face unlock was switched off. */
  data object NoScreenLock : LockSentence

  /** The lock's file cannot be read. */
  data object Unreadable : LockSentence

  /** The second entry of a new PIN was not the first. */
  data object NewPinsDiffer : LockSentence
}

/** The two questions before everything is deleted for a forgotten PIN. */
enum class ForgotQuestion {
  EXPLAIN,
  SURE,
}
