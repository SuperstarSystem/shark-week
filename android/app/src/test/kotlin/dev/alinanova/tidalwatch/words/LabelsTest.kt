package dev.alinanova.tidalwatch.words

import android.content.Context
import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.lists.GEAR_SUGGESTIONS
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The words for keys: the English ones are the web app's, and every built-in key has one. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class LabelsTest {
  private val app: Context = RuntimeEnvironment.getApplication()

  private val golden =
      JSONObject(checkNotNull(javaClass.getResource("/golden/lists.json")).readText())

  private fun JSONArray.strings() = List(length(), ::getString)

  private fun JSONArray.choices() =
      List(length()) { getJSONObject(it).run { getString("key") to getString("label") } }

  @Test
  fun `every built-in symptom and thing has a label`() {
    assertEquals(DEFAULT_SYMPTOMS, SYMPTOM_LABELS.keys.toList())
    assertEquals(GEAR_SUGGESTIONS, GEAR_LABELS.keys.toList())
  }

  @Test
  fun `the English symptoms, things and flow words are the web app's`() {
    val symptoms = golden.getJSONArray("defaultSymptoms").strings()
    val gear = golden.getJSONArray("gearSuggestions").strings()
    val flows = golden.getJSONArray("flows").strings()

    assertEquals(symptoms, DEFAULT_SYMPTOMS.map { symptomLabel(app, it) })
    assertEquals(gear, GEAR_SUGGESTIONS.map { gearLabel(app, it) })
    assertEquals(flows, FlowLevel.entries.map { flowLabel(app, it) })
  }

  @Test
  fun `the English theme names and check-in modes are the web app's`() {
    // Only this app can match the wallpaper.
    val themes = (ThemeName.entries - ThemeName.WALLPAPER).map { it.key to themeLabel(app, it) }
    val modes = CheckinMode.entries.map { it.key to checkinLabel(app, it) }

    assertEquals(golden.getJSONArray("themes").choices(), themes)
    assertEquals(golden.getJSONArray("checkins").choices(), modes)
    assertEquals("Match my wallpaper", themeLabel(app, ThemeName.WALLPAPER))
  }

  @Test
  fun `the user's own word is shown as typed, in any language`() {
    assertEquals("żcramps", symptomLabel(app, "żcramps"))
    assertEquals("Żtape", gearLabel(app, "Żtape"))

    loadOtherLanguage()

    // A label of English, and not the key: that is "back pain".
    assertEquals("Back pain", symptomLabel(app, "Back pain"))
    assertEquals("Tape", gearLabel(app, "Tape"))
    assertEquals("żback pain", symptomLabel(app, "back pain"))
    assertEquals("żtape", gearLabel(app, "tape"))
  }

  @Test
  fun `a typed word names a built-in by key or label, in either case`() {
    assertEquals("back pain", builtInSymptom(app, "  Back PAIN "))
    assertEquals("STP", builtInGear(app, "stp"))
    assertNull(builtInSymptom(app, "sore knees"))
    assertNull(builtInSymptom(app, "żcramps"))
    assertNull(builtInGear(app, "cramps"))
  }

  @Test
  fun `a typed word is read in the language of the moment`() {
    assertNull(builtInSymptom(app, "ŻCramps"))

    loadOtherLanguage()

    assertEquals("cramps", builtInSymptom(app, "ŻCRAMPS"))
    assertEquals("cramps", builtInSymptom(app, "cramps"))
    assertEquals("binder", builtInGear(app, "żBinder"))
    assertNull(builtInSymptom(app, "Cramps"))
  }
}
