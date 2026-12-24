package dev.alinanova.tidalwatch.data

import androidx.room3.Entity
import androidx.room3.ForeignKey
import java.time.LocalDate

/**
 * One symptom of a day. [position] keeps the order the symptoms were given in. The row goes when
 * its day goes.
 */
@Entity(
    tableName = "day_symptom",
    primaryKeys = ["date", "symptom"],
    foreignKeys =
        [
            ForeignKey(
                entity = DayLogEntity::class,
                parentColumns = ["date"],
                childColumns = ["date"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
internal data class DaySymptomEntity(val date: LocalDate, val position: Int, val symptom: String)
