package dev.alinanova.tidalwatch.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import dev.alinanova.tidalwatch.core.model.FlowLevel
import java.time.LocalDate

/** One logged day. Its symptoms are rows of their own, [DaySymptomEntity]. */
@Entity(tableName = "day_log")
internal data class DayLogEntity(
    @PrimaryKey val date: LocalDate,
    val flow: FlowLevel?,
    val note: String,
)
