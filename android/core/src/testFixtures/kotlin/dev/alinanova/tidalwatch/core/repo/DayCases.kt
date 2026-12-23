package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel

private val OTHER = DayLog(MARCH_5, null, listOf("tired"), "")
private val CHANGED = DayLog(MARCH_1, FlowLevel.HEAVY, emptyList(), "")
private val EMPTY = DayLog(MARCH_1, null, emptyList(), "")

/** Days with only one thing in them: each of these counts as logged. */
private val SPARSE =
    listOf(
        DayLog(MARCH_1, FlowLevel.NONE, emptyList(), ""),
        OTHER,
        DayLog(MARCH_6, null, emptyList(), " "),
    )

internal val DAY_CASES: List<ContractCase<LogRepository>> =
    listOf(
        leadsTo("saveDay adds a day", some(logs = listOf(LOGGED, OTHER))) { saveDay(OTHER) },
        leadsTo("saveDay replaces the log of its date", some(logs = listOf(CHANGED))) {
          saveDay(CHANGED)
        },
        leadsTo("saveDay keeps a day with one thing in it", some(logs = SPARSE)) {
          SPARSE.forEach { saveDay(it) }
        },
        keeps("saveDay of an empty day that is not there") {
          saveDay(EMPTY.copy(date = MARCH_5))
        },
        leadsTo("updateDay adds a day", some(logs = listOf(LOGGED, OTHER))) {
          var given: DayLog? = LOGGED
          updateDay(MARCH_5) {
            given = it
            OTHER
          }
          check(given == null) { "A day that is not logged must be given as null" }
        },
        leadsTo(
            "updateDay changes the log it is given",
            some(logs = listOf(LOGGED.copy(flow = FlowLevel.HEAVY))),
        ) {
          var given: DayLog? = null
          updateDay(MARCH_1) {
            given = it
            it?.copy(flow = FlowLevel.HEAVY)
          }
          check(given == LOGGED) { "Expected to be given $LOGGED, was given $given" }
        },
        leadsTo("updateDay removes a day on null", some(logs = emptyList())) {
          updateDay(MARCH_1) { null }
        },
        leadsTo("updateDay removes a day left empty", some(logs = emptyList())) {
          updateDay(MARCH_1) { EMPTY }
        },
        keeps("updateDay of a day that is not there, with null") { updateDay(MARCH_5) { null } },
        keeps("updateDay of a day that is not there, left empty") {
          updateDay(MARCH_5) { EMPTY.copy(date = MARCH_5) }
        },
        keeps("updateDay refuses a log of another date") {
          for (wrong in listOf(OTHER, EMPTY.copy(date = MARCH_5))) {
            val failure = runCatching { updateDay(MARCH_1) { wrong } }.exceptionOrNull()
            check(failure is IllegalArgumentException) { "Expected a refusal, got $failure" }
            check(failure.message.orEmpty().none { it.isDigit() }) { "A date is in the message" }
          }
        },
        keeps("updateDay changes nothing when the change throws") {
          val thrown = "made up"
          val failure = runCatching { updateDay(MARCH_1) { error(thrown) } }.exceptionOrNull()
          check(failure?.message == thrown) { "Expected what was thrown, got $failure" }
        },
        leadsTo("clearDay removes the log and nothing else", some(logs = emptyList())) {
          clearDay(MARCH_1)
        },
        keeps("clearDay of a day that is not there") { clearDay(MARCH_5) },
    )
