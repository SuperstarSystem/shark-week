package dev.alinanova.tidalwatch.ui.settings

import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.backup.BackupNote
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate

// All of it made up.
private val FIRST = LocalDate.of(2024, 1, 5)

/** A file with three shark weeks and forty logged days. */
internal val MADE_UP_FILE =
    BackupLooked.Holds(
        BackupData(
            History(
                sharkWeeks = (0L until 3).map { SharkWeek(FIRST.plusDays(it * 28), null) },
                logs =
                    (0L until 40)
                        .map { DayLog(FIRST.plusDays(it), FlowLevel.LIGHT, emptyList(), "") }
                        .associateBy { it.date },
            ),
            Settings(),
        ),
        emptyList(),
        savedOn = LocalDate.of(2024, 3, 20),
    )

/** A load with something of every kind left out. */
internal val LOADED_WITH_NOTES =
    BackupSentence.Loaded(
        BackupLoaded.EVERYTHING,
        BackupNote.Kind.entries.mapIndexed { index, kind -> BackupNote(kind, 1 + index % 2) },
    )
