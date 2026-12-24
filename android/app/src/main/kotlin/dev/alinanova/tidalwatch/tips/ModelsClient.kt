package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.tips.ModelChoice

/** The most models that are believed of a list, from the server or from the file. */
internal const val MAX_MODELS = 200

/** What came of asking for the list of models. No answer holds anything of the key. */
internal sealed interface ModelsAnswer {
  /** The models the key can ask for tips, newest first. Never empty. */
  data class Models(val models: List<ModelChoice>) : ModelsAnswer

  /** The key was refused. */
  data object WrongKey : ModelsAnswer

  /** Too much has been asked for now. */
  data object Busy : ModelsAnswer

  /** It failed, or the answer held no model that could be used. */
  data object Failed : ModelsAnswer

  /** Connecting failed before any byte was sent. */
  data object NotSent : ModelsAnswer
}

/** Asks which models there are. */
internal fun interface ModelsClient {
  /**
   * The list for [key], which is all that is sent: one request for each page, never a retry. The
   * key never appears in what this returns or throws. Cancelling it gives the request up.
   */
  suspend fun list(key: String): ModelsAnswer
}
