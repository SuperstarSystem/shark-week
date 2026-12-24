package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tips.ModelChoices
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
import dev.alinanova.tidalwatch.core.tips.modelChoices
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

private val READ_AGAIN = 1.seconds

/**
 * The list of models the user's key can ask. It is asked for when a key has just been saved and
 * when the model chooser is opened, and at no other time. One request at a time, run in [scope].
 *
 * [screenSettings] are what the screens are given: see `tellingUnread`. As with [Tips], the key is
 * read in the [writes] queue, the request runs outside it, and its answer is kept in the queue
 * again, only if the key has not been removed or replaced in between.
 */
internal class ModelList(
    private val client: ModelsClient,
    private val stores: TipsStores,
    /** The settings as the screens have them: a file that cannot be read is said, not retried. */
    private val screenSettings: SettingsRepository,
    private val writes: Writes,
    scope: CoroutineScope,
) {
  private val slot = RequestSlot<ModelsSentence?>(scope, idle = null)

  /** Whether the chooser has been opened since the key was saved: only then is a lack told. */
  @Volatile private var opened = false

  val choices: Flow<ModelChoices> =
      combine(
              stores.tips.kept
                  .map { it.models }
                  .retryWhen { _, _ ->
                    emit(emptyList())
                    delay(READ_AGAIN)
                    true
                  },
              // A file that cannot be read shows the default, said once, and is looked at again
              // only
              // after the next save or when the chooser is next watched.
              screenSettings.settings.map { it.tipsModel },
              slot.progress,
              ::modelChoices,
          )
          .distinctUntilChanged()

  /**
   * "Save key" has been tapped: what was opened before counts for the old key. It is noted here and
   * not in [keySaved], which runs after the save and could forget a chooser opened meanwhile.
   */
  fun savingKey() {
    opened = false
  }

  /** A key has been saved. A request made with the one before it is given up. */
  fun keySaved() {
    slot.abandon()
    ask()
  }

  /** The model chooser has been opened. Without a key nothing is sent. */
  fun open() {
    opened = true
    ask()
  }

  /** "Remove key": the list was that key's. */
  fun removeKey() {
    slot.abandon()
    writes.write {
      // Again, for a request that was started since and read the key before it went.
      slot.abandon()
      failureOf { stores.tips.clearModels() }
    }
  }

  /** For "Delete everything", which removes the file the list is in. */
  fun abandon() = slot.abandon()

  private fun ask() = slot.start { claim ->
    var key: String? = null
    failureOf { key = writes.await { if (claim.isCurrent) stores.reader.read() else null } }
    key?.let { request(claim, it) }
  }

  private suspend fun request(claim: RequestSlot<ModelsSentence?>.Claim, key: String) {
    if (slot.progress.value == ModelsSentence.NOT_LOADED) claim.show(null)
    val answer = client.answerFor(key)
    // Nothing may get out: it would reach the scope and end the app.
    failureOf { writes.await { if (claim.isCurrent) settle(claim, answer) } }
  }

  private suspend fun settle(claim: RequestSlot<ModelsSentence?>.Claim, answer: ModelsAnswer) {
    val kept =
        answer is ModelsAnswer.Models && failureOf { stores.tips.keepModels(answer.models) } == null
    when {
      kept -> claim.show(null)
      answer == ModelsAnswer.WrongKey -> claim.show(ModelsSentence.WRONG_KEY)
      // A refused key stays refused, whatever a later request runs into. An answer with models
      // says that the key works, even if the list could not be kept.
      answer !is ModelsAnswer.Models && slot.progress.value == ModelsSentence.WRONG_KEY -> Unit
      opened && !hasList() -> claim.show(ModelsSentence.NOT_LOADED)
      answer is ModelsAnswer.Models -> claim.show(null)
    }
  }

  /** False too when the file cannot be read: there is then no list to show. */
  private suspend fun hasList(): Boolean {
    var has = false
    failureOf { has = stores.tips.kept.first().models.isNotEmpty() }
    return has
  }
}

// As with the tips, whatever the client throws is dropped unread.
private suspend fun ModelsClient.answerFor(key: String): ModelsAnswer =
    try {
      list(key)
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      ModelsAnswer.Failed
    }
