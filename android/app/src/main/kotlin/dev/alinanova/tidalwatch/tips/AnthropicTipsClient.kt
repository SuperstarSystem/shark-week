package dev.alinanova.tidalwatch.tips

import com.anthropic.models.ErrorType
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import dev.alinanova.tidalwatch.core.tips.TIPS_SYSTEM
import java.net.URL
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

private const val MESSAGES_PATH = "/v1/messages"
private const val MAX_TOKENS = 2000L
private const val UNAUTHORIZED = 401
private const val NOT_FOUND = 404
private const val TOO_MANY_REQUESTS = 429

/**
 * Asks through Anthropic's Java library, over the app's own HTTP layer ([OkHttpTransport]).
 *
 * Exactly one request: the library does not retry, OkHttp neither sends again nor follows a
 * redirect. Nothing is logged, and what goes wrong is told by the answer alone, never by an
 * exception.
 */
internal class AnthropicTipsClient private constructor(private val calls: AnthropicCalls) :
    TipsClient {
  constructor() : this(AnthropicCalls(anthropicOnly(ANTHROPIC_URL), TimeLimits()))

  /** Where the requests go. */
  val address: URL
    get() = URL("${calls.base}$MESSAGES_PATH")

  override suspend fun ask(key: String, model: String, text: String): TipsAnswer {
    val params = tipsParams(model, text)
    // Read within the call, so that an answer the library cannot make sense of is a broken one. A
    // body of just `null` gives no message at all.
    val outcome = calls.call(key) { read(requireNotNull(it.messages().create(params))) }
    return when (outcome) {
      is Outcome.Answered -> outcome.value
      is Outcome.Refused -> refused(outcome)
      Outcome.Broken -> TipsAnswer.Failed(connection = true)
      Outcome.NotSent -> TipsAnswer.NotSent
    }
  }

  private fun refused(outcome: Outcome.Refused): TipsAnswer =
      when {
        outcome.status == UNAUTHORIZED -> TipsAnswer.WrongKey
        outcome.status == TOO_MANY_REQUESTS -> TipsAnswer.Busy
        // The path is fixed, so what was not found is the model. A 404 that does not say so in the
        // API's own words, from something between, is just an error.
        outcome.status == NOT_FOUND && outcome.type == ErrorType.NOT_FOUND_ERROR ->
            TipsAnswer.NoSuchModel
        else -> TipsAnswer.Failed(connection = false)
      }

  companion object {
    /** For tests only: another [address], shorter [limits] and a step before anything is sent. */
    fun forTest(
        address: URL,
        limits: TimeLimits,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        beforeSending: () -> Unit = {},
    ): AnthropicTipsClient {
      val base = URL(address.protocol, address.host, address.port, "")
      return AnthropicTipsClient(AnthropicCalls(base, limits, dispatcher, beforeSending))
    }
  }
}

/** Field by field what the web app sends; a golden test compares them. */
internal fun tipsParams(model: String, text: String): MessageCreateParams =
    MessageCreateParams.builder()
        .model(model)
        .maxTokens(MAX_TOKENS)
        .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
        .system(TIPS_SYSTEM)
        .addUserMessage(text)
        .build()

/**
 * Reads an answer of success as the web app does. A refusal is looked for before the content, so
 * that text sent along with one is never shown.
 */
private fun read(message: Message): TipsAnswer =
    if (message._stopReason().asKnown().getOrNull() == StopReason.REFUSAL) TipsAnswer.Declined
    else words(message)

private fun words(message: Message): TipsAnswer {
  val content = message._content()
  val blocks = content.asKnown().getOrNull()
  // Content of some other shape is no answer; none at all is an answer with no words.
  if (blocks == null && !content.isMissing() && !content.isNull()) {
    return TipsAnswer.Failed(connection = true)
  }
  val text =
      blocks
          .orEmpty()
          .mapNotNull { it.text().getOrNull()?._text()?.asKnown()?.getOrNull() }
          .joinToString("")
          .trim()
  return if (text.isEmpty()) TipsAnswer.Declined else TipsAnswer.Tips(text)
}
