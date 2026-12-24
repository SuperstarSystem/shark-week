package dev.alinanova.tidalwatch.backup

import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.json.JSONException
import org.json.JSONObject

private const val FOLDER = "folder"
private const val NAME = "name"
private const val LAST_ON = "lastOn"
private const val MARK = "mark"
private const val BEGUN = "begun"
private const val SINCE = "since"

/**
 * The file of [BackupPrefs]: a JSON object in UTF-8. A damaged file reads as no folder, so that it
 * cannot stop the app; a file that cannot be read from the disk is not damaged, and that error is
 * passed on.
 */
internal object BackupPrefsSerializer : Serializer<KeptFolder> {
  override val defaultValue = KeptFolder()

  // The exceptions are dropped on purpose: there is no log, and one could quote the file.
  override suspend fun readFrom(input: InputStream): KeptFolder =
      try {
        val json = JSONObject(input.readBytes().decodeToString())
        KeptFolder(
            folder = if (json.has(FOLDER)) json.getString(FOLDER) else null,
            name = json.optString(NAME),
            lastOn = json.date(LAST_ON),
            mark = json.optString(MARK),
            begun = json.date(BEGUN),
            since = json.date(SINCE),
        )
      } catch (expected: JSONException) {
        defaultValue
      } catch (expected: DateTimeParseException) {
        defaultValue
      }

  override suspend fun writeTo(t: KeptFolder, output: OutputStream) {
    val json =
        JSONObject()
            .put(FOLDER, t.folder)
            .put(NAME, t.name)
            .put(LAST_ON, t.lastOn?.toString())
            .put(MARK, t.mark)
            .put(BEGUN, t.begun?.toString())
            .put(SINCE, t.since?.toString())
    output.write(json.toString().encodeToByteArray())
  }

  private fun JSONObject.date(name: String): LocalDate? =
      if (has(name)) LocalDate.parse(getString(name)) else null
}
