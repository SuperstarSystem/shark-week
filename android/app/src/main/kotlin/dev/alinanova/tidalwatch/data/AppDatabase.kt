package dev.alinanova.tidalwatch.data

import android.content.Context
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver

internal const val DATABASE_NAME = "tidalwatch.db"

/**
 * The logs. A change to a table needs a higher version, a migration and a test of it. The schema of
 * each version is exported to `app/schemas`.
 */
@Database(entities = [SharkWeekEntity::class], version = 1, exportSchema = true)
@ColumnTypeConverters(DateConverters::class)
internal abstract class AppDatabase : RoomDatabase() {
  abstract fun sharkWeekDao(): SharkWeekDao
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
        .build()
