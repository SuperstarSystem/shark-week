package dev.alinanova.tidalwatch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.dataStoreFile
import dev.alinanova.tidalwatch.core.model.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job

internal fun settingsFile(context: Context) = context.dataStoreFile(SETTINGS_FILE_NAME)

/**
 * Runs [block] with a store of its own and then closes it, waiting until the file is free. The next
 * call is as a new start of the app.
 */
internal suspend fun <R> withSettingsStore(
    context: Context,
    transform: ByteTransform = ByteTransform.NONE,
    block: suspend (DataStore<Settings>) -> R,
): R {
  val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  return try {
    block(settingsStore(context, scope, transform))
  } finally {
    scope.cancel()
    scope.coroutineContext.job.join()
  }
}
