package dev.alinanova.tidalwatch.data

import androidx.datastore.core.Serializer
import dev.alinanova.tidalwatch.core.backup.settingsFromJson
import dev.alinanova.tidalwatch.core.backup.settingsToJson
import dev.alinanova.tidalwatch.core.model.Settings
import java.io.InputStream
import java.io.OutputStream
import java.nio.BufferUnderflowException
import javax.crypto.BadPaddingException

/**
 * The settings as the store holds them. [rewrite] is not in the file. The store writes only a value
 * that differs from the one it has, and a damaged file reads as the defaults, so a reset to the
 * defaults would leave its bytes, which may hold the user's own words. Counting [rewrite] up makes
 * the value differ while the settings stay as they are, so no observer sees anything in between.
 */
internal data class StoredSettings(val settings: Settings, val rewrite: Int = 0)

/**
 * The settings file: the JSON of a backup's `settings` object in UTF-8, with [transform] applied
 * around it.
 *
 * A damaged file gives `Settings()` and does not fail, so that it cannot stop the app from
 * starting. A file that cannot be read from the disk is not damaged: that error is passed on, and
 * DataStore then writes nothing, so that what is in the file is not lost.
 */
internal class SettingsSerializer(private val transform: ByteTransform) :
    Serializer<StoredSettings> {
  override val defaultValue = StoredSettings(Settings())

  override suspend fun readFrom(input: InputStream): StoredSettings {
    val stored = input.readBytes()
    val json = decoded(stored) ?: return defaultValue
    return StoredSettings(settingsFromJson(json.decodeToString()))
  }

  override suspend fun writeTo(t: StoredSettings, output: OutputStream) {
    output.write(transform.encode(settingsToJson(t.settings).encodeToByteArray()))
  }

  /**
   * What was encoded in [stored], or null if it is damaged. [ByteTransform] lists how that shows.
   */
  // The exceptions are dropped on purpose: there is no log, and one could quote the file.
  private fun decoded(stored: ByteArray): ByteArray? =
      try {
        transform.decode(stored)
      } catch (expected: BadPaddingException) {
        null
      } catch (expected: IllegalArgumentException) {
        null
      } catch (expected: BufferUnderflowException) {
        null
      }
}
