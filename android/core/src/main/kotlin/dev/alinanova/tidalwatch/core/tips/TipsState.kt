package dev.alinanova.tidalwatch.core.tips

/**
 * What the Tips card shows. It is in :core because the ui package may not import the tips package
 * of :app. It never holds the key, only whether there is one.
 */
data class TipsState(
    val hasKey: Boolean,
    /** A request is under way. */
    val busy: Boolean,
    /** Today's tips, or empty when there are none. */
    val tips: String,
    /** The sentence under the tips, or null when there is nothing to say. */
    val sentence: TipsSentence?,
)

/**
 * Which of the web app's sentences the card shows. The words are string resources in :app, so no
 * entry carries any text.
 */
enum class TipsSentence {
  /** The key was refused. */
  WRONG_KEY,
  /** Claude has too much to do right now. */
  BUSY,
  /** Any other error answer. */
  WENT_WRONG,
  /** Claude declined, or answered with no text. */
  NO_TIPS,
  /** The chosen model is not there to be asked. */
  NO_SUCH_MODEL,
  /** No answer came. */
  NOT_REACHED,
  /** The request made on opening the app did not bring tips. */
  OPENING_FAILED,
  /** The phone is offline, so the request made on opening the app waits. */
  WAITING_FOR_CONNECTION,
}
