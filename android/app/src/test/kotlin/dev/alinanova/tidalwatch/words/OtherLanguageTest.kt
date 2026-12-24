package dev.alinanova.tidalwatch.words

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.wording.neverShowHits
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** That the tests' second language loads, and only where it is asked for. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class OtherLanguageTest {
  private val app = RuntimeEnvironment.getApplication()

  @Test
  fun `the app, an activity and another configuration read it`() {
    loadOtherLanguage()

    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    val larger = Configuration(app.resources.configuration).apply { fontScale = 1.3f }

    for (context in listOf(app, activity, app.createConfigurationContext(larger))) {
      assertEquals("żcramps", context.getString(R.string.symptom_cramps))
    }
    // What the file does not have stays English.
    assertEquals("Home", app.getString(R.string.tab_home))
  }

  @Test
  fun `its plural forms are chosen by Android's rules for Polish`() {
    loadOtherLanguage()

    val said =
        listOf(0, 1, 2, 5, 11, 22).map {
          app.resources.getQuantityString(R.plurals.history_length, it, it)
        }

    assertEquals(
        listOf("0 żwiele", "1 żjeden", "2 żkilka", "5 żwiele", "11 żwiele", "22 żkilka"),
        said,
    )
  }

  @Test
  fun `a test that does not ask for it reads English`() {
    RuntimeEnvironment.setQualifiers("+pl-rPL")

    assertEquals("cramps", app.getString(R.string.symptom_cramps))
  }

  @Test
  fun `it keeps the content rules`() {
    val fixture = checkNotNull(javaClass.getResource("/other-language/strings.xml")).readText()

    // The made-up "ż" would hide a word from the search, so it is taken off first.
    assertEquals(emptyList<String>(), neverShowHits(fixture.replace("ż", "")))
  }
}
