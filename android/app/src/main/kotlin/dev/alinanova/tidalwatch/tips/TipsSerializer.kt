package dev.alinanova.tidalwatch.tips

import androidx.datastore.core.Serializer
import dev.alinanova.tidalwatch.core.model.isModelId
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val DATE = "date"
private const val TIPS = "tips"
private const val OPENED_ON = "openedOn"
private const val MODELS = "models"
private const val ID = "id"
private const val NAME = "name"

/**
 * The tips file: a JSON object in UTF-8. A damaged file reads as nothing kept, so that it cannot
 * stop the app; a file that cannot be read from the disk is not damaged, and that error is passed
 * on. In a file that is still JSON, damage to the list of models does not take the tips with it,
 * nor the other way round.
 */
internal object TipsSerializer : Serializer<KeptTips> {
  override val defaultValue = KeptTips()

  // The exceptions are dropped on purpose: there is no log, and one could quote the file.
  override suspend fun readFrom(input: InputStream): KeptTips {
    val json =
        try {
          JSONObject(input.readBytes().decodeToString())
        } catch (expected: JSONException) {
          return defaultValue
        }
    return tips(json).copy(models = models(json))
  }

  private fun tips(json: JSONObject): KeptTips =
      try {
        KeptTips(json.date(DATE), json.optString(TIPS), json.date(OPENED_ON))
      } catch (expected: JSONException) {
        defaultValue
      } catch (expected: DateTimeParseException) {
        defaultValue
      }

  /** None, unless every entry is sound. A file from before there was a list has none. */
  private fun models(json: JSONObject): List<ModelChoice> =
      try {
        val list = if (json.has(MODELS)) json.getJSONArray(MODELS) else JSONArray()
        List(minOf(list.length(), MAX_MODELS)) { list.getJSONObject(it).model() }
      } catch (expected: JSONException) {
        emptyList()
      }

  private fun JSONObject.model(): ModelChoice {
    val id = getString(ID)
    val name = getString(NAME)
    if (!isModelId(id) || name.isBlank()) throw JSONException("Not a model")
    return ModelChoice(id, name)
  }

  override suspend fun writeTo(t: KeptTips, output: OutputStream) {
    val json =
        JSONObject()
            .put(DATE, t.date?.toString())
            .put(TIPS, t.tips)
            .put(OPENED_ON, t.openedOn?.toString())
    val models = t.models.map { JSONObject().put(ID, it.id).put(NAME, it.name) }
    json.put(MODELS, JSONArray(models))
    output.write(json.toString().encodeToByteArray())
  }

  private fun JSONObject.date(name: String): LocalDate? =
      if (has(name)) LocalDate.parse(getString(name)) else null
}
