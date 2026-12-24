package dev.alinanova.tidalwatch.core.model

// What a repository keeps of the days it is given. It is here, and not in each repository, so that
// every one of them and the backup reader follow the same rule.

/**
 * This log as it is kept: symptoms in the order given, each one once, the first of a repeat kept,
 * and the note no longer than the longest ([cutNote]). Null when nothing is logged, as such a day
 * is not kept.
 */
fun DayLog.asKept(): DayLog? =
    copy(symptoms = symptoms.distinct(), note = cutNote(note)).takeUnless { it.isEmpty }

/** This history with every day log as it is kept ([DayLog.asKept]). The rest stays as it is. */
fun History.asKept(): History =
    History(
        sharkWeeks = sharkWeeks,
        logs = logs.values.mapNotNull { it.asKept() }.associateBy { it.date },
        notStart = notStart,
    )
