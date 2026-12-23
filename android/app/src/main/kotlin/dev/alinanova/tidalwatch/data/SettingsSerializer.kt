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
 * The settings file: the JSON of a backup's `settings` object in UTF-8, with [transform] applied
 * around it.
 *
 * A damaged file gives `Settings()` and does not fail, so that it cannot stop the app from
 * starting. A file that cannot be read from the disk is not damaged: that error is passed on, and
 * DataStore then writes nothing, so that what is in the file is not lost.
 */
internal class SettingsSerializer(private val transform: ByteTransform) : Serializer<Settings> {
  override val defaultValue = Settings()

  override suspend fun readFrom(input: InputStream): Settings {
    val stored = input.readBytes()
    val json = decoded(stored) ?: return defaultValue
    return settingsFromJson(json.decodeToString())
  }

  override suspend fun writeTo(t: Settings, output: OutputStream) {
    output.write(transform.encode(settingsToJson(t).encodeToByteArray()))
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
