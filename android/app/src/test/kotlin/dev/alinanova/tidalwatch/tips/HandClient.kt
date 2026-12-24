package dev.alinanova.tidalwatch.tips

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job

/** One request the [HandClient] was given, and the answer it waits for. */
internal class Asked(val key: String, val model: String, val text: String) {
  val answer = CompletableDeferred<TipsAnswer>()
}

/** One request for the list that the [HandModelsClient] was given. */
internal class AskedList(
    val key: String,
    /** The request's own coroutine. It completes when the answer has been dealt with. */
    val job: Job,
) {
  val answer = CompletableDeferred<ModelsAnswer>()
}

/** The list of models by hand. Its list of requests can be read from any thread. */
internal class HandModelsClient : ModelsClient {
  val asked = CopyOnWriteArrayList<AskedList>()

  override suspend fun list(key: String): ModelsAnswer {
    val request = AskedList(key, currentCoroutineContext().job)
    asked += request
    return request.answer.await()
  }
}

/** A client whose answers the test gives by hand. */
internal class HandClient : TipsClient {
  val asked = mutableListOf<Asked>()

  /** Runs when a request arrives, before it waits. */
  var arrived: suspend () -> Unit = {}

  override suspend fun ask(key: String, model: String, text: String): TipsAnswer {
    val request = Asked(key, model, text)
    asked += request
    arrived()
    return request.answer.await()
  }
}
