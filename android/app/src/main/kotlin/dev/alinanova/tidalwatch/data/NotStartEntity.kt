package dev.alinanova.tidalwatch.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import java.time.LocalDate

/** A date the user said was not the start of a shark week. */
@Entity(tableName = "not_a_start")
internal data class NotStartEntity(@PrimaryKey val date: LocalDate)
