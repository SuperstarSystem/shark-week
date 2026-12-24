package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.tips.TipsSentence
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.ui.common.Writes
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

private val READ_AGAIN = 1.seconds

/**
 * The tips from Claude: asked for by a tap or once a day on opening, kept for the rest of the day.
 * One request at a time, run in [scope] so that leaving Home does not lose it.
 *
 * What is sent is put together in the [writes] queue, after every save asked for before; the
 * request itself runs outside it. Its answer is kept in the queue again, and only if nothing has
 * removed the key or deleted everything in between.
 */
internal class Tips(
    private val client: TipsClient,
    private val stores: TipsStores,
    private val today: Flow<LocalDate>,
    private val writes: Writes,
    private val scope: CoroutineScope,
) {
  private val slot = RequestSlot(scope, Progress()) { it.copy(busy = false) }

  val state: Flow<TipsState> =
      combine(
              stores.keys.hasKey,
              slot.progress,
              // A file that cannot be read shows as no tips, and is looked at again.
              stores.tips.kept.retryWhen { _, _ ->
                emit(KeptTips())
                delay(READ_AGAIN)
                true
              },
              today,
          ) { hasKey, progress, kept, day ->
            val sentence = progress.said?.takeIf { it.day == day }?.sentence
            TipsState(hasKey, progress.busy, kept.tipsOn(day), sentence)
          }
          .distinctUntilChanged()

  /** "Get tips" and "More tips". */
  fun get() = slot.start { claim ->
    claim.show(Progress())
    val worked = failureOf { send(claim) { stores.tapQuestion(it) } } == null
    if (!worked) slot.say(claim, TipsSentence.WENT_WRONG, today.first())
  }

  /**
   * For each time the app is opened. It asks at most once a day, and only if that is on. The place
   * for a request is taken only when there may be one, so that a tap meanwhile is not lost.
   */
  fun onOpened() {
    scope.launch {
      var mayAsk = false
      failureOf { mayAsk = stores.mayAskOnOpening(today.first()) }
      if (!mayAsk) return@launch
      slot.start { claim ->
        var asking = false
        val failure = failureOf {
          send(claim) { day -> stores.openingQuestion(day).also { asking = it != null } }
        }
        // A failure before anything was to be sent is left unsaid: tips on opening may be off.
        if (failure != null && asking) slot.say(claim, TipsSentence.OPENING_FAILED, today.first())
      }
    }
  }

  /**
   * "Save key". A blank field is ignored. If the save fails, there is no new key, and the queue has
   * it said. [saved] runs in the queue, and only once the key really is kept.
   */
  fun saveKey(text: String, saved: () -> Unit = {}) {
    val key = text.trim()
    if (key.isEmpty()) return
    writes.write {
      stores.keys.save(key)
      saved()
    }
  }

  /**
   * "Remove key": gives up a request under way, and takes today's tips and tips on opening with the
   * key. The day of the last automatic request stays, so that saving a key again cannot cause a
   * second one.
   */
  fun removeKey() {
    slot.abandon()
    writes.write {
      val failures =
          listOfNotNull(
              failureOf { stores.keys.remove() },
              // Again, for a request that was started since and read the key before it went.
              failureOf { slot.abandon() },
              failureOf { stores.tips.clearTips() },
              failureOf { stores.settings.update { it.copy(tipsOnOpen = false) } },
          )
      // Each step was tried; the queue has the first failure said.
      failures.firstOrNull()?.let { throw it }
    }
  }

  /** Before a backup is loaded: a request under way is about data that is going. */
  fun giveUpRequest() = slot.abandon()

  /**
   * After a backup is loaded: removes the saved tips, which are about other data. The day of the
   * last automatic request stays. False when they could not be removed from the file; they are not
   * shown or sent again while the app runs all the same. It runs inside the queue.
   */
  suspend fun forgetKept(): Boolean = failureOf { stores.tips.clearTips() } == null

  /**
   * The step for "Delete everything". It runs inside the queue, so it calls the stores directly.
   * The key goes first, so that a request started in the middle finds none or is given up.
   */
  suspend fun delete() {
    val failures =
        listOfNotNull(
            failureOf { stores.keys.remove() },
            failureOf { slot.abandon() },
            failureOf { stores.tips.clear() },
        )
    val first = failures.firstOrNull() ?: return
    failures.drop(1).forEach(first::addSuppressed)
    throw first
  }

  private suspend fun send(
      claim: RequestSlot<Progress>.Claim,
      prepare: suspend (LocalDate) -> Question?,
  ) {
    val question = writes.await { if (claim.isCurrent) prepare(today.first()) else null } ?: return
    claim.show(Progress(busy = true))
    val answer = client.answerTo(question)
    writes.await { if (claim.isCurrent) settle(claim, question.mark, answer) }
  }

  private suspend fun settle(
      claim: RequestSlot<Progress>.Claim,
      mark: OpeningMark?,
      answer: TipsAnswer,
  ) {
    if (answer is TipsAnswer.Tips) {
      stores.addTips(today.first(), answer.text)
      return
    }
    if (mark == null) {
      sentenceFor(answer)?.let { slot.say(claim, it, today.first()) }
    } else if (answer == TipsAnswer.NotSent) {
      stores.tips.unmarkOpened(mark)
      slot.say(claim, TipsSentence.WAITING_FOR_CONNECTION, today.first())
    } else if (answer == TipsAnswer.NoSuchModel) {
      // Also unasked: only the user can pick another, so it has to be said.
      slot.say(claim, TipsSentence.NO_SUCH_MODEL, today.first())
    } else {
      slot.say(claim, TipsSentence.OPENING_FAILED, today.first())
    }
  }
}

// The client says what went wrong in its answer. Anything it throws is dropped unread.
private suspend fun TipsClient.answerTo(question: Question): TipsAnswer =
    try {
      ask(question.key, question.model, question.text)
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      TipsAnswer.Failed(connection = false)
    }

private fun RequestSlot<Progress>.say(
    claim: RequestSlot<Progress>.Claim,
    sentence: TipsSentence,
    day: LocalDate,
) = claim.show(Progress(progress.value.busy, Said(sentence, day)))

/** The sentence after a tap. */
private fun sentenceFor(answer: TipsAnswer): TipsSentence? =
    when (answer) {
      is TipsAnswer.Tips -> null
      TipsAnswer.WrongKey -> TipsSentence.WRONG_KEY
      TipsAnswer.Busy -> TipsSentence.BUSY
      TipsAnswer.NoSuchModel -> TipsSentence.NO_SUCH_MODEL
      TipsAnswer.Declined -> TipsSentence.NO_TIPS
      TipsAnswer.NotSent -> TipsSentence.NOT_REACHED
      is TipsAnswer.Failed ->
          if (answer.connection) TipsSentence.NOT_REACHED else TipsSentence.WENT_WRONG
    }
