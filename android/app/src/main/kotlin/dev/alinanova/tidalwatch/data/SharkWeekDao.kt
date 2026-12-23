package dev.alinanova.tidalwatch.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import java.time.LocalDate

@Dao
internal interface SharkWeekDao {
  @Query("SELECT * FROM shark_week ORDER BY start") suspend fun all(): List<SharkWeekEntity>

  @Upsert suspend fun upsert(week: SharkWeekEntity)

  /** Leaves a week that already starts that day as it is. */
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIfNew(week: SharkWeekEntity)

  @Insert suspend fun insert(weeks: List<SharkWeekEntity>)

  @Query("UPDATE shark_week SET `end` = :end WHERE start = :start")
  suspend fun setEnd(start: LocalDate, end: LocalDate?)

  @Query("DELETE FROM shark_week WHERE start = :start") suspend fun delete(start: LocalDate)

  @Query("DELETE FROM shark_week") suspend fun deleteAll()
}
