package dev.alinanova.tidalwatch.core.lists

import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.model.TipsModel
import dev.alinanova.tidalwatch.core.tips.TIPS_SYSTEM
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Compares the lists, keys and default settings with the web app's own. The file is written by
 * android/tools/golden/generate.mjs.
 */
class ListsGoldenTest {
  private val golden: JsonObject =
      Json.parseToJsonElement(
              checkNotNull(javaClass.getResource("/golden/lists.json")) {
                    "golden/lists.json is missing"
                  }
                  .readText(),
          )
          .jsonObject

  /** A list the web app has and this test does not read would go unchecked. */
  @Test
  fun readsEveryListInTheFile() {
    val header = setOf("appVersion", "indexCommit", "swCommit", "sourceSha256")
    val compared =
        setOf(
            "defaultSymptoms",
            "gearSuggestions",
            "sharkFacts",
            "headsUp",
            "checkinShark",
            "checkinOther",
            "flows",
            "themes",
            "checkins",
            "defaultSettings",
            "tipsSystem",
        )
    assertEquals(header + compared, golden.keys)
  }

  @Test
  fun plainListsMatchTheWebApp() {
    assertEquals(strings("defaultSymptoms"), DEFAULT_SYMPTOMS)
    assertEquals(strings("gearSuggestions"), GEAR_SUGGESTIONS)
    assertEquals(strings("sharkFacts"), SHARK_FACTS)
    assertEquals(strings("flows"), FlowLevel.entries.map { it.key })
  }

  @Test
  fun messagesMatchTheWebApp() {
    assertEquals(messages("headsUp"), HEADS_UP)
    assertEquals(messages("checkinShark"), CHECKIN_SHARK)
    assertEquals(messages("checkinOther"), CHECKIN_OTHER)
  }

  @Test
  fun tipsInstructionsMatchTheWebApp() {
    assertEquals(golden.getValue("tipsSystem").string(), TIPS_SYSTEM)
  }

  @Test
  fun themesMatchTheWebApp() {
    // Only this app can match the wallpaper.
    val shared = ThemeName.entries - ThemeName.WALLPAPER

    assertEquals(keysAndLabels("themes"), shared.map { it.key to it.label })
  }

  @Test
  fun checkinModesMatchTheWebApp() {
    assertEquals(keysAndLabels("checkins"), CheckinMode.entries.map { it.key to it.label })
  }

  @Test
  fun defaultSettingsMatchTheWebApp() {
    val web = golden.getValue("defaultSettings").jsonObject
    val settings = Settings()

    // Bound to one phone, so not part of Settings: they never go in a backup.
    val phoneOnly = setOf("apiKey", "lock", "bio", "autoTipsDate", "lastTips")
    val compared =
        setOf(
            "headsUp",
            "notify",
            "lastNotified",
            "gear",
            "customGear",
            "customSymptoms",
            "model",
            "includeNotes",
            "theme",
            "checkin",
            "tide",
            "autoTips",
        )
    assertEquals(phoneOnly + compared, web.keys)

    assertEquals(web.getValue("headsUp").jsonPrimitive.int, settings.headsUpDays)
    assertEquals(web.getValue("notify").jsonPrimitive.boolean, settings.remindersOn)
    assertEquals(JsonNull, web.getValue("lastNotified"))
    assertEquals(null, settings.lastNotified)
    assertEquals(web.getValue("gear").strings(), settings.gear)
    assertEquals(web.getValue("customGear").strings(), settings.customGear)
    assertEquals(web.getValue("customSymptoms").strings(), settings.customSymptoms)
    assertEquals(TipsModel.fromKey(web.getValue("model").string()), settings.tipsModel)
    assertEquals(web.getValue("includeNotes").jsonPrimitive.boolean, settings.includeNotes)
    assertEquals(ThemeName.fromKey(web.getValue("theme").string()), settings.theme)
    assertEquals(CheckinMode.fromKey(web.getValue("checkin").string()), settings.checkin)
    assertEquals(web.getValue("tide").jsonPrimitive.boolean, settings.tide)
    assertEquals(web.getValue("autoTips").jsonPrimitive.boolean, settings.tipsOnOpen)
  }

  private fun strings(name: String): List<String> = golden.getValue(name).strings()

  private fun messages(name: String): List<Message> =
      golden.getValue(name).jsonArray.map { item ->
        val message = item.jsonObject
        assertEquals(setOf("title", "body"), message.keys)
        Message(message.getValue("title").string(), message.getValue("body").string())
      }

  private fun keysAndLabels(name: String): List<Pair<String, String>> =
      golden.getValue(name).jsonArray.map { item ->
        val choice = item.jsonObject
        assertEquals(setOf("key", "label"), choice.keys)
        choice.getValue("key").string() to choice.getValue("label").string()
      }

  private fun JsonElement.string(): String {
    val primitive = jsonPrimitive
    check(primitive.isString) { "not a string: $primitive" }
    return primitive.content
  }

  private fun JsonElement.strings(): List<String> = jsonArray.map { it.string() }
}
