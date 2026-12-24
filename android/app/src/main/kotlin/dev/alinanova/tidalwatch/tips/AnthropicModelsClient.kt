package dev.alinanova.tidalwatch.tips

import com.anthropic.models.models.ModelCapabilities
import com.anthropic.models.models.ModelInfo
import com.anthropic.models.models.ModelListPage
import com.anthropic.models.models.ModelListParams
import dev.alinanova.tidalwatch.core.model.isModelId
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import java.net.URL
import kotlin.jvm.optionals.getOrNull
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** The largest page the API gives, so that one request is nearly always all there is. */
private const val PAGE_SIZE = 1000L

/** Far more pages than there could be models for: an answer that goes on is not believed. */
private const val MAX_PAGES = 10
private const val MAX_NAME_LENGTH = 100
private const val UNAUTHORIZED = 401
private const val TOO_MANY_REQUESTS = 429

/** What breaks a line or stands for a tab: a space, so that words do not run together. */
private val BREAKS = Regex("[\\t\\n\\x0B\\x0C\\r\\x85\\x{2028}\\x{2029}]")

/**
 * Control and format characters, which show as nothing or turn the text around them: among them
 * those that set the writing direction and those of no width.
 */
private val UNSEEN = Regex("[\\p{Cc}\\p{Cf}]")

/**
 * What is read of one page. [next] is what to ask the following page with, when there is [more].
 */
private data class Page(val models: List<ModelChoice>, val more: Boolean, val next: String?)

/**
 * The list of models through Anthropic's Java library, over the same HTTP layer as the tips. The
 * time limit is for the whole list, not for each page of it.
 */
internal class AnthropicModelsClient private constructor(private val calls: AnthropicCalls) :
    ModelsClient {
  constructor() : this(AnthropicCalls(anthropicOnly(ANTHROPIC_URL), TimeLimits()))

  override suspend fun list(key: String): ModelsAnswer =
      from(key, TimeSource.Monotonic.markNow(), after = null, asked = emptySet(), found = listOf())

  /** The list from the page that follows [after], with what was [found] on the pages before. */
  private suspend fun from(
      key: String,
      started: TimeMark,
      after: String?,
      asked: Set<String>,
      found: List<ModelChoice>,
  ): ModelsAnswer {
    val left = calls.limits.whole - started.elapsedNow()
    val outcome = calls.call(key, left) { read(it.models().list(params(after))) }
    return when (outcome) {
      is Outcome.Answered -> {
        val page = outcome.value
        val all = found + page.models
        // A cursor that was used already would ask for a page a second time.
        val next = page.next?.takeIf { it !in asked && asked.size + 1 < MAX_PAGES }
        when {
          !page.more -> whole(all)
          next == null -> ModelsAnswer.Failed
          else -> from(key, started, next, asked + next, all)
        }
      }
      is Outcome.Refused ->
          when (outcome.status) {
            UNAUTHORIZED -> ModelsAnswer.WrongKey
            TOO_MANY_REQUESTS -> ModelsAnswer.Busy
            else -> ModelsAnswer.Failed
          }
      Outcome.Broken -> ModelsAnswer.Failed
      // After a first page, something has been sent.
      Outcome.NotSent -> if (after == null) ModelsAnswer.NotSent else ModelsAnswer.Failed
    }
  }

  companion object {
    /** For tests only: another [address] and shorter [limits]. */
    fun forTest(address: URL, limits: TimeLimits): AnthropicModelsClient {
      val base = URL(address.protocol, address.host, address.port, "")
      return AnthropicModelsClient(AnthropicCalls(base, limits))
    }
  }
}

private fun params(after: String?): ModelListParams {
  val params = ModelListParams.builder().limit(PAGE_SIZE)
  if (after != null) params.afterId(after)
  return params.build()
}

private fun read(page: ModelListPage): Page {
  val answer = page.response()
  return Page(
      answer.data().mapNotNull(::usable),
      answer._hasMore().asKnown().getOrNull() == true,
      // It goes back to the server, so it is sent only if it is shaped like the id it names.
      answer._lastId().asKnown().getOrNull()?.takeIf(::isModelId),
  )
}

// Of more models than anyone could choose among, the first are kept, which are the newest: an
// answer that long is odd, but a list from it serves better than none.
private fun whole(found: List<ModelChoice>): ModelsAnswer {
  val models = found.distinctBy { it.id }.take(MAX_MODELS)
  return if (models.isEmpty()) ModelsAnswer.Failed else ModelsAnswer.Models(models)
}

/** The model as a choice, or null when it is not one to offer: the tips request would fail. */
private fun usable(model: ModelInfo): ModelChoice? {
  val id = model._id().asKnown().getOrNull()?.takeIf(::isModelId)
  val retired = model._lifecycle().asKnown().getOrNull() == ModelInfo.Lifecycle.RETIRED
  val fits = model._capabilities().asKnown().getOrNull()?.let(::takesLowEffort) == true
  if (id == null || retired || !fits) return null
  val name = model._displayName().asKnown().getOrNull().orEmpty().shown()
  return ModelChoice(id, if (name.isEmpty()) id else name.cut())
}

/** The tips request sets the low effort, which not every model takes. */
private fun takesLowEffort(capabilities: ModelCapabilities): Boolean {
  val effort = capabilities._effort().asKnown().getOrNull()
  val low = effort?._low()?.asKnown()?.getOrNull()
  return effort?._supported()?.asKnown()?.getOrNull() == true &&
      low?._supported()?.asKnown()?.getOrNull() == true
}

/** A name from the server as it may be shown: on one line, with nothing hidden in it. */
private fun String.shown(): String = replace(BREAKS, " ").replace(UNSEEN, "").trim()

/** Short enough for a list, and not cut through the middle of a character. */
private fun String.cut(): String = take(MAX_NAME_LENGTH).dropLastWhile(Char::isHighSurrogate).trim()
