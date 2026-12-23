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
 * The phone's SQLite is usually built to overwrite what is deleted. It is asked for all the same,
 * so that a deleted note does not stay in the file on a phone whose SQLite is not.
 */
private object WipeWhatIsDeleted : RoomDatabase.Callback() {
  override suspend fun onOpen(connection: SQLiteConnection) {
    connection.execSQL("PRAGMA secure_delete = ON")
  }
}

/**
 * Room lets the last writes be lost if the phone loses power. A tap that was saved has to stay
 * saved, and this app writes too little for the difference in speed to show.
 *
 * This and [WipeWhatIsDeleted] are settings of a connection. They rely on this driver having its
 * own pool of connections: for a driver without one, Room calls `onOpen` only for the first
 * connection it opens. Check them again when the driver changes.
 */
private object SyncEveryWrite : RoomDatabase.Callback() {
  override suspend fun onOpen(connection: SQLiteConnection) {
    connection.execSQL("PRAGMA synchronous = FULL")
  }
}

/**
 * The one place that builds the database. It takes the driver, so that the database can be
 * encrypted later without changing who uses it. By default it is the phone's own SQLite.
 *
 * A file that its driver cannot read is taken for a damaged one, and Android's own handling deletes
 * it and starts an empty one. So an encrypted file must never be opened with this plain default.
 */
internal fun appDatabase(
    context: Context,
    driver: SQLiteDriver = AndroidSQLiteDriver(),
): AppDatabase =
    Room.databaseBuilder<AppDatabase>(context.applicationContext, DATABASE_NAME)
        .setDriver(driver)
        .addCallback(SyncEveryWrite)
        .addCallback(WipeWhatIsDeleted)
        .build()
