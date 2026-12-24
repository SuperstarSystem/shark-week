package dev.alinanova.tidalwatch.words

import android.content.Context
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.home.headsUpIndex
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val ARRAYS =
    listOf(
        R.array.shark_facts,
        R.array.heads_up_titles,
        R.array.heads_up_bodies,
        R.array.checkin_shark_titles,
        R.array.checkin_shark_bodies,
        R.array.checkin_other_titles,
        R.array.checkin_other_bodies,
    )

/** The shark facts and the messages: the English ones are the web app's. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class FactsAndMessagesTest {
  private val app: Context = RuntimeEnvironment.getApplication()

  private val golden =
      JSONObject(checkNotNull(javaClass.getResource("/golden/lists.json")).readText())

  private fun JSONArray.messages() =
      List(length()) { getJSONObject(it).run { Message(getString("title"), getString("body")) } }

  private fun messages(kind: ReminderKind): List<Message> {
    val texts = ReminderTexts(app)
    return List(texts.count(kind)) { texts.at(kind, it) }
  }

  private fun lengths() = ARRAYS.map { app.resources.getStringArray(it).size }

  @Test
  fun `the English facts are the web app's, in its order`() {
    val web = golden.getJSONArray("sharkFacts")
    val facts = SharkFacts(app)

    assertEquals(List(web.length(), web::getString), List(facts.count, facts::at))
  }

  @Test
  fun `the English messages are the web app's, in its order`() {
    val lists =
        mapOf(
            ReminderKind.HEADS_UP to "headsUp",
            ReminderKind.CHECKIN_SHARK to "checkinShark",
            ReminderKind.CHECKIN_OTHER to "checkinOther",
        )

    assertEquals(ReminderKind.entries.toSet(), lists.keys)
    for ((kind, name) in lists) {
      assertEquals(golden.getJSONArray(name).messages(), messages(kind))
    }
  }

  @Test
  fun `each title has its body, and each list has its English length in another language`() {
    val english = lengths()

    // The facts, then the titles and bodies of each kind of message.
    assertEquals(listOf(30, 5, 5, 5, 5, 5, 5), english)
    loadOtherLanguage()
    assertNotEquals("Sharks existed before trees did.", SharkFacts(app).at(english[0] - 2))
    assertEquals(english, lengths())
  }

  @Test
  fun `the banner has one heads-up for each day, in turn`() {
    val day = LocalDate.parse("2024-03-20")

    val picked = (0L..5L).map { headsUpIndex(day.plusDays(it), 5) }

    // 20 March 2024 is day 19802 counted from 1970.
    assertEquals(listOf(2, 3, 4, 0, 1, 2), picked)
    assertEquals(4, headsUpIndex(LocalDate.parse("1969-12-31"), 5))
  }
}
