package dev.alinanova.tidalwatch.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import java.time.LocalDate

/** One shark week. `end` is null while it is not logged. */
@Entity(tableName = "shark_week")
internal data class SharkWeekEntity(@PrimaryKey val start: LocalDate, val end: LocalDate?)
