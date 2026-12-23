package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.TipsModel
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun JSONArray.strings() = List(length()) { getString(it) }

private fun JSONObject.history(): History {
  val ends = getJSONObject("ends")
  val logs = getJSONObject("logs")
  val weeks =
      getJSONArray("starts").strings().map { start ->
        val end = if (ends.has(start)) LocalDate.parse(ends.getString(start)) else null
        SharkWeek(LocalDate.parse(start), end)
      }
  val days =
      logs.keys().asSequence().associate { date ->
        val day = logs.getJSONObject(date)
        LocalDate.parse(date) to
            DayLog(
                LocalDate.parse(date),
                FlowLevel.fromKey(day.getString("flow")),
                day.getJSONArray("symptoms").strings(),
                day.getString("note"),
            )
      }
  return History(weeks, days)
}

/** What the client is given is what the web app would have sent, for its golden histories. */
@RunWith(RobolectricTestRunner::class)
class TipsGoldenTest {
  private val cases: List<JSONObject> = run {
    val resource = checkNotNull(javaClass.getResource("/golden/request.json"))
    val all = JSONObject(resource.readText()).getJSONArray("cases")
    List(all.length()) { all.getJSONObject(it) }
  }

  @Test
  fun `the text and the model sent are the web app's`() = bench {
    withKey()
    assertTrue(cases.isNotEmpty())
    for (case in cases) {
      val today = LocalDate.parse(case.getString("today"))
      val model = checkNotNull(TipsModel.fromKey(case.getString("model")))
      day.value = today
      logs.replaceAll(case.history())
      settings.replaceAll(
          Settings(
              tipsModel = model,
              includeNotes = case.getBoolean("includeNotes"),
              gear = case.getJSONArray("gear").strings(),
          )
      )
      store.clear()
      val given = case.getString("alreadyGiven")
      if (given.isNotEmpty()) store.keep(today, given)

      get()

      val name = case.getString("name")
      assertEquals(name, case.getString("userMessage"), client.asked.last().text)
      assertEquals(name, model, client.asked.last().model)
      answer(TipsAnswer.Busy)
    }
  }
}
