package dev.alinanova.tidalwatch.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Upsert
import java.time.LocalDate

@Dao
internal interface DayLogDao {
  @Query("SELECT * FROM day_log") suspend fun all(): List<DayLogEntity>

  @Query("SELECT * FROM day_log WHERE date = :date")
  suspend fun find(date: LocalDate): DayLogEntity?

  /** Updates the row in place. Replacing it would delete the day's symptoms with it. */
  @Upsert suspend fun upsert(day: DayLogEntity)

  @Insert suspend fun insert(days: List<DayLogEntity>)

  @Query("DELETE FROM day_log WHERE date = :date") suspend fun delete(date: LocalDate)

  @Query("DELETE FROM day_log") suspend fun deleteAll()
}
