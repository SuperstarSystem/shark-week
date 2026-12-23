package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.History

// The steps the log cases are made of.

/** Waits until [expected] is what is logged. */
internal suspend fun LogRepository.await(expected: History) =
    history.await(expected) { "shark weeks ${it.sharkWeeks}, logs ${it.logs}, not ${it.notStart}" }

/** A case in which [change], made to a repository holding [from], leads to [to]. */
internal fun leadsTo(
    name: String,
    to: History,
    from: History = SOME,
    change: suspend LogRepository.() -> Unit,
) =
    ContractCase<LogRepository>(name) { repo ->
      repo.replaceAll(from)
      repo.await(from)
      repo.change()
      repo.await(to)
    }

/**
 * A case in which [change] leaves what [from] holds as it is. Another change is made after it, and
 * the state must then show that one alone, so that a late or unwanted change cannot slip by.
 */
internal fun keeps(
    name: String,
    from: History = SOME,
    change: suspend LogRepository.() -> Unit,
) =
    leadsTo(name, History(from.sharkWeeks, from.logs, from.notStart + APRIL_2), from) {
      change()
      markNotStart(listOf(APRIL_2))
    }
