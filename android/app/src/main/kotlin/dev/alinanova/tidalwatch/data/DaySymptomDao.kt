package dev.alinanova.tidalwatch.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import java.time.LocalDate

@Dao
internal interface DaySymptomDao {
  @Query("SELECT * FROM day_symptom ORDER BY date, position")
  suspend fun all(): List<DaySymptomEntity>

  @Query("SELECT * FROM day_symptom WHERE date = :date ORDER BY position")
  suspend fun of(date: LocalDate): List<DaySymptomEntity>

  @Insert suspend fun insert(symptoms: List<DaySymptomEntity>)

  @Query("DELETE FROM day_symptom WHERE date = :date") suspend fun delete(date: LocalDate)

  @Query("DELETE FROM day_symptom") suspend fun deleteAll()
}
