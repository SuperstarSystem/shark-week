package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.TipsModel
import kotlinx.coroutines.CompletableDeferred

/** One request the [HandClient] was given, and the answer it waits for. */
internal class Asked(val key: String, val model: TipsModel, val text: String) {
  val answer = CompletableDeferred<TipsAnswer>()
}

/** A client whose answers the test gives by hand. */
internal class HandClient : TipsClient {
  val asked = mutableListOf<Asked>()

  /** Runs when a request arrives, before it waits. */
  var arrived: suspend () -> Unit = {}

  override suspend fun ask(key: String, model: TipsModel, text: String): TipsAnswer {
    val request = Asked(key, model, text)
    asked += request
    arrived()
    return request.answer.await()
  }
}
