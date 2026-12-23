package dev.alinanova.tidalwatch.tips

import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.json.JSONException
import org.json.JSONObject

private const val DATE = "date"
private const val TIPS = "tips"
private const val OPENED_ON = "openedOn"

/**
 * The tips file: a JSON object in UTF-8. A damaged file reads as nothing kept, so that it cannot
 * stop the app; a file that cannot be read from the disk is not damaged, and that error is passed
 * on.
 */
internal object TipsSerializer : Serializer<KeptTips> {
  override val defaultValue = KeptTips()

  // The exceptions are dropped on purpose: there is no log, and one could quote the file.
  override suspend fun readFrom(input: InputStream): KeptTips =
      try {
        val json = JSONObject(input.readBytes().decodeToString())
        KeptTips(json.date(DATE), json.optString(TIPS), json.date(OPENED_ON))
      } catch (expected: JSONException) {
        defaultValue
      } catch (expected: DateTimeParseException) {
        defaultValue
      }

  override suspend fun writeTo(t: KeptTips, output: OutputStream) {
    val json =
        JSONObject()
            .put(DATE, t.date?.toString())
            .put(TIPS, t.tips)
            .put(OPENED_ON, t.openedOn?.toString())
    output.write(json.toString().encodeToByteArray())
  }

  private fun JSONObject.date(name: String): LocalDate? =
      if (has(name)) LocalDate.parse(getString(name)) else null
}
