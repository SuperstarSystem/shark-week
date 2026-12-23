package dev.alinanova.tidalwatch.data

import android.content.Context
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL

internal const val DATABASE_NAME = "tidalwatch.db"

/**
 * The logs. A change to a table needs a higher version, a migration and a test of it. The schema of
 * each version is exported to `app/schemas`.
 */
@Database(
    entities =
        [
            SharkWeekEntity::class,
            DayLogEntity::class,
            DaySymptomEntity::class,
            NotStartEntity::class,
        ],
    version = 1,
    exportSchema = true,
)
@ColumnTypeConverters(DateConverters::class, FlowConverters::class)
internal abstract class AppDatabase : RoomDatabase() {
  abstract fun sharkWeekDao(): SharkWeekDao

  abstract fun dayLogDao(): DayLogDao

  abstract fun daySymptomDao(): DaySymptomDao

  abstract fun notStartDao(): NotStartDao
}

/**
 * Room lets the last writes be lost if the phone loses power. A tap that was saved has to stay
 * saved, and this app writes too little for the difference in speed to show.
 */
private object SyncEveryWrite : RoomDatabase.Callback() {
  override suspend fun onOpen(connection: SQLiteConnection) {
    connection.execSQL("PRAGMA synchronous = FULL")
  }
}

/**
 * The one place that builds the database. It takes the driver, so that the database can be
 * encrypted later without changing who uses it. By default it is the phone's own SQLite.
 */
internal fun appDatabase(
    context: Context,
    driver: SQLiteDriver = AndroidSQLiteDriver(),
): AppDatabase =
    Room.databaseBuilder<AppDatabase>(context.applicationContext, DATABASE_NAME)
        .setDriver(driver)
        .addCallback(SyncEveryWrite)
        .build()
