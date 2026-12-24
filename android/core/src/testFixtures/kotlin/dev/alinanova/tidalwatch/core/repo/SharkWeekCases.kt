package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.SharkWeek

private val NEW = SharkWeek(MARCH_6, APRIL_2)

internal val SHARK_WEEK_CASES: List<ContractCase<LogRepository>> =
    listOf(
        leadsTo(
            "addStart adds a shark week in its place",
            some(sharkWeeks = listOf(ENDED, SharkWeek(MARCH_6, null), OPEN)),
        ) {
          addStart(MARCH_6)
        },
        keeps("addStart on a start that is there keeps its end") { addStart(MARCH_1) },
        leadsTo(
            "setEnd sets and takes away an end",
            // An end before its start is kept: the caller checks what it passes.
            some(sharkWeeks = listOf(SharkWeek(MARCH_1, null), SharkWeek(APRIL_2, MARCH_1))),
        ) {
          setEnd(MARCH_1, null)
          setEnd(APRIL_2, MARCH_1)
        },
        keeps("setEnd without that start") { setEnd(MARCH_5, MARCH_6) },
        leadsTo(
            "changeSharkWeek with no old start adds a shark week",
            some(sharkWeeks = listOf(ENDED, NEW, OPEN)),
        ) {
          changeSharkWeek(null, NEW.start, NEW.end)
        },
        leadsTo(
            "changeSharkWeek with an unknown old start only adds",
            some(sharkWeeks = listOf(ENDED, NEW, OPEN)),
        ) {
          changeSharkWeek(MARCH_5, NEW.start, NEW.end)
        },
        leadsTo(
            "changeSharkWeek moves a shark week",
            some(sharkWeeks = listOf(SharkWeek(MARCH_5, MARCH_6), OPEN)),
        ) {
          changeSharkWeek(MARCH_1, MARCH_5, MARCH_6)
        },
        leadsTo(
            "changeSharkWeek can change only the end",
            some(sharkWeeks = listOf(SharkWeek(MARCH_1, null), OPEN)),
        ) {
          changeSharkWeek(MARCH_1, MARCH_1, null)
        },
        leadsTo(
            "changeSharkWeek onto another start gives it the new end",
            some(sharkWeeks = listOf(SharkWeek(MARCH_1, MARCH_6))),
        ) {
          changeSharkWeek(APRIL_2, MARCH_1, MARCH_6)
        },
        leadsTo(
            "changeSharkWeek onto another start takes its end away",
            some(sharkWeeks = listOf(SharkWeek(MARCH_1, null))),
        ) {
          changeSharkWeek(APRIL_2, MARCH_1, null)
        },
        leadsTo(
            "changeSharkWeek with no old start replaces the end of one there",
            some(sharkWeeks = listOf(SharkWeek(MARCH_1, MARCH_6), OPEN)),
        ) {
          changeSharkWeek(null, MARCH_1, MARCH_6)
        },
        leadsTo("removeSharkWeek keeps the logs", some(sharkWeeks = listOf(OPEN))) {
          removeSharkWeek(MARCH_1)
        },
        keeps("removeSharkWeek without that start") { removeSharkWeek(MARCH_5) },
    )
