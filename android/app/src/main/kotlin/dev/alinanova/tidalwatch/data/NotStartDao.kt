package dev.alinanova.tidalwatch.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

@Dao
internal interface NotStartDao {
  @Query("SELECT * FROM not_a_start") suspend fun all(): List<NotStartEntity>

  /** Dates that are already there are passed over. */
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(dates: List<NotStartEntity>)

  @Query("DELETE FROM not_a_start") suspend fun deleteAll()
}
