package dev.alinanova.tidalwatch.wording

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.lists.GEAR_SUGGESTIONS
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tips.buildSummary
import java.time.LocalDate
import kotlin.reflect.KProperty0

/*
 * Scan 2: the texts built into :core. A new public list of texts has to be added here, and the test
 * of the lists' coverage fails until it is. The shark facts and the messages are string arrays of
 * :app's resources, which scan 1 reads.
 */

val CORE_TEXT_LISTS: List<KProperty0<List<String>>> = listOf(::DEFAULT_SYMPTOMS, ::GEAR_SUGGESTIONS)

/** The texts of one list of strings, named [name]. */
fun listTexts(name: String, items: List<String>): List<GuardedText> {
  check(items.isNotEmpty()) { "The list $name is empty" }
  return items.mapIndexed { index, item -> GuardedText(":core $name[$index]", item) }
}

/** The words :core's enums hold: their keys. The words shown for them are resources. */
private fun enumTexts(): List<GuardedText> =
    listOf(
            FlowLevel.entries.map { "FlowLevel.$it" to it.key },
            ThemeName.entries.map { "ThemeName.$it" to it.key },
            CheckinMode.entries.map { "CheckinMode.$it" to it.key },
        )
        .flatten()
        .map { (name, text) -> GuardedText(":core $name", text) }

/**
 * What `buildSummary` writes by itself, over made-up data that takes each of its ways: nothing
 * logged, a shark week that is active or over, an unsure and a steady guess, notes and no notes.
 */
private fun summaryTexts(): List<GuardedText> {
  val today = LocalDate.of(2026, 1, 1)
  fun weeks(count: Int, sinceLatest: Long, end: LocalDate?) =
      (0 until count).map { SharkWeek(today.minusDays(sinceLatest + 28L * it), end) }
  val logged =
      mapOf(
          today to DayLog(today, FlowLevel.LIGHT, listOf("x"), "x"),
          today.minusDays(1) to DayLog(today.minusDays(1), null, emptyList(), "x"),
      )
  val cases =
      mapOf(
          "nothing logged" to (History() to Settings()),
          "active, unsure" to
              (History(weeks(2, 1, null), logged) to
                  Settings(gear = listOf("x"), includeNotes = true)),
          "over, steady" to (History(weeks(5, 10, today.minusDays(5)), logged) to Settings()),
          "one gap" to (History(weeks(2, 10, today.minusDays(5))) to Settings()),
      )
  return cases.map { (case, data) ->
    GuardedText(":core buildSummary, $case", buildSummary(data.first, data.second, today))
  }
}

/** Scan 2: every built-in text of :core. */
fun coreTexts(): List<GuardedText> =
    CORE_TEXT_LISTS.flatMap { listTexts(it.name, it.get()) } + enumTexts() + summaryTexts()

private val TEXT_LIST = Regex("""List<String>\??""")
private val QUALIFIER = Regex("""\b\w+\.|\s""")

/**
 * The public top-level properties in [files] that hold a list of texts and are not among [named],
 * and those with no written type, which could be such a list.
 */
fun unnamedTextLists(files: List<KoFileDeclaration>, named: Set<String>): List<String> =
    files
        .flatMap { it.properties(includeNested = false) }
        .filter { it.hasPublicOrDefaultModifier }
        .mapNotNull { property ->
          val type = property.type?.text?.replace(QUALIFIER, "")
          when {
            type == null -> "${property.name} has no written type: write it"
            TEXT_LIST.matches(type) && property.name !in named ->
                "${property.name} is a list of texts the wording guard does not read"
            else -> null
          }
        }
