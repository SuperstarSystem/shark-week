package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

private val ONE_WEEK = History(listOf(SharkWeek(MARCH_1, null)))
private val REPLACEMENT = History(listOf(SharkWeek(MARCH_6, null)))

private val WHOLE_CASES: List<ContractCase<LogRepository>> =
    listOf(
        ContractCase("a new repository holds nothing") { repo -> repo.await(History()) },
        ContractCase("a collector sees a change made while it collects") { repo ->
          coroutineScope {
            val seen = MutableStateFlow<History?>(null)
            val collecting = launch { repo.history.collect { seen.value = it } }
            seen.filterNotNull().await(History())
            repo.addStart(MARCH_1)
            seen.filterNotNull().await(ONE_WEEK)
            collecting.cancel()
          }
        },
        ContractCase("read gives what is logged now, after each change") { repo ->
          check(repo.read() == History()) { "new: ${repo.read()}" }
          repo.addStart(MARCH_1)
          check(repo.read() == ONE_WEEK) { "after a start: ${repo.read()}" }
          repo.deleteEverything()
          check(repo.read() == History()) { "after a delete: ${repo.read()}" }
        },
        leadsTo(
            "markNotStart adds to the dates remembered",
            some(notStart = setOf(MARCH_5, MARCH_6)),
        ) {
          markNotStart(listOf(MARCH_5, MARCH_6, MARCH_5))
        },
        keeps("markNotStart of a date that is remembered") { markNotStart(listOf(MARCH_6)) },
        keeps("markNotStart of no dates") { markNotStart(emptyList()) },
        leadsTo("replaceAll leaves nothing of what was there", REPLACEMENT) {
          replaceAll(REPLACEMENT)
        },
        leadsTo("deleteEverything leaves nothing", History()) { deleteEverything() },
        leadsTo("deleteEverything on an empty repository", ONE_WEEK, from = History()) {
          deleteEverything()
          addStart(MARCH_1)
        },
    )

/** What every [LogRepository] must do. */
object LogRepositoryContract {
  val cases: List<ContractCase<LogRepository>> =
      WHOLE_CASES + DAY_CASES + DAY_RULE_CASES + SHARK_WEEK_CASES
}
