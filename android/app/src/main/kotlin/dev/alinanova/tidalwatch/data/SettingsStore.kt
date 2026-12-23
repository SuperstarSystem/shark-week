package dev.alinanova.tidalwatch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.dataStoreFile
import dev.alinanova.tidalwatch.core.model.Settings
import kotlinx.coroutines.CoroutineScope

internal const val SETTINGS_FILE_NAME = "settings.json"

/**
 * The one place that makes the settings store. The file is in the app's private storage and goes
 * into the phone's backup. Only one store may use it at a time: it is in use until [scope] has
 * ended. [transform] is how the file can be encrypted later; by default it holds the plain JSON.
 */
internal fun settingsStore(
    context: Context,
    scope: CoroutineScope,
    transform: ByteTransform = ByteTransform.NONE,
): DataStore<Settings> =
    DataStoreFactory.create(serializer = SettingsSerializer(transform), scope = scope) {
      context.applicationContext.dataStoreFile(SETTINGS_FILE_NAME)
    }
