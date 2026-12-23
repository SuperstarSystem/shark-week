package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.DayLog

// The rules for days, tried through every function that takes days in.

private val REPEATED =
    LOGGED.copy(symptoms = listOf("cramps", "tired", "cramps", "bloated", "tired"))
private val ONCE = LOGGED.copy(symptoms = listOf("cramps", "tired", "bloated"))
private val REVERSED = LOGGED.copy(symptoms = listOf("bloated", "tired", "cramps"))

/** A function that takes a day in, as a case calls it on a repository that holds [SOME]. */
private class Writer(val name: String, val write: suspend LogRepository.(DayLog) -> Unit)

private val WRITERS =
    listOf(
        Writer("saveDay") { saveDay(it) },
        Writer("updateDay") { log -> updateDay(log.date) { log } },
        Writer("replaceAll") { replaceAll(some(logs = listOf(it))) },
    )

internal val DAY_RULE_CASES: List<ContractCase<LogRepository>> = WRITERS.flatMap { writer ->
  listOf(
      leadsTo(
          "${writer.name} keeps the order of symptoms and drops repeats",
          some(logs = listOf(ONCE)),
      ) {
        writer.write(this, REPEATED)
      },
      leadsTo("${writer.name} keeps a new order of symptoms", some(logs = listOf(REVERSED))) {
        writer.write(this, ONCE)
        await(some(logs = listOf(ONCE)))
        writer.write(this, REVERSED)
      },
      leadsTo("${writer.name} does not keep an empty day", some(logs = emptyList())) {
        writer.write(this, DayLog(MARCH_1, null, emptyList(), ""))
      },
  )
}
