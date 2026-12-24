package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.TipsModel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The body that is really sent, for every case of request.json, against the web app's. */
@RunWith(RobolectricTestRunner::class)
class TipsRequestGoldenTest {
  @Test
  fun `every body matches the web app's`() {
    val golden = JSONObject(checkNotNull(javaClass.getResource("/golden/request.json")).readText())
    val cases = golden.getJSONArray("cases")

    FakeServer().use { server ->
      val client = AnthropicTipsClient.forTest(server.url, LIMITS)
      for (index in 0 until cases.length()) {
        val case = cases.getJSONObject(index)
        val model = checkNotNull(TipsModel.fromKey(case.getString("model")))

        runBlocking { client.ask(MARKER_KEY, model, case.getString("userMessage")) }

        assertEquals(
            case.getString("name"),
            plain(case.getJSONObject("body")),
            plain(JSONObject(server.requests[index].body)),
        )
      }
      assertEquals(cases.length(), server.requests.size)
    }
  }
}
