package dev.alinanova.tidalwatch.tips

/** What came of asking Claude for tips. No answer holds anything of the key or of the request. */
internal sealed interface TipsAnswer {
  /** Claude's words. */
  data class Tips(val text: String) : TipsAnswer

  /** The key was refused. */
  data object WrongKey : TipsAnswer

  /** Claude has too much to do right now. */
  data object Busy : TipsAnswer

  /** There is no such model for this key: it has been retired, or was never open to it. */
  data object NoSuchModel : TipsAnswer

  /**
   * It failed. [connection] is true when the connection broke, or no readable answer came after
   * something was sent: the web app says it could not reach Claude. It is false for any other error
   * status.
   */
  data class Failed(val connection: Boolean) : TipsAnswer

  /** Claude declined, or answered with no text. */
  data object Declined : TipsAnswer

  /** Connecting failed before any byte was sent. */
  data object NotSent : TipsAnswer
}

/** The one way out of the phone. */
internal fun interface TipsClient {
  /**
   * Sends [text] to [model] with [key]: exactly one request, never a retry. The key never appears
   * in what this returns or throws. Cancelling it gives the request up.
   */
  suspend fun ask(key: String, model: String, text: String): TipsAnswer
}
