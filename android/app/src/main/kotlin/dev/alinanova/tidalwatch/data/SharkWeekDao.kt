package dev.alinanova.tidalwatch.data

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

@Dao
internal interface SharkWeekDao {
  @Query("SELECT * FROM shark_week ORDER BY start") suspend fun all(): List<SharkWeekEntity>

  @Upsert suspend fun upsert(week: SharkWeekEntity)
}
