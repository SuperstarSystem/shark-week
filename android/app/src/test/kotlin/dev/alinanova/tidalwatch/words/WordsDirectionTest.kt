package dev.alinanova.tidalwatch.words

import androidx.compose.ui.unit.LayoutDirection.Ltr
import androidx.compose.ui.unit.LayoutDirection.Rtl
import dev.alinanova.tidalwatch.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Which way the words run, whatever the phone's own language. */
@RunWith(RobolectricTestRunner::class)
class WordsDirectionTest {
  private fun ofTheApps() =
      directionOf(RuntimeEnvironment.getApplication().getString(R.string.tab_home))

  @Test
  @Config(qualifiers = "ar-rEG-ldrtl")
  fun `English words on an Arabic phone run left to right`() = assertEquals(Ltr, ofTheApps())

  @Test
  @Config(qualifiers = "fa-ldrtl")
  fun `English words on a Persian phone run left to right`() = assertEquals(Ltr, ofTheApps())

  @Test
  @Config(qualifiers = "en-rXA")
  fun `the accented made-up words run left to right`() = assertEquals(Ltr, ofTheApps())

  @Test
  @Config(qualifiers = "ar-rXB-ldrtl")
  fun `the right to left made-up words run right to left`() = assertEquals(Rtl, ofTheApps())

  @Test
  fun `real words run the way their letters do`() {
    assertEquals(Rtl, directionOf("الرئيسية"))
    assertEquals(Rtl, directionOf("בית"))
    assertEquals(Rtl, directionOf("🦈 בית"))
    assertEquals(Ltr, directionOf("Start"))
  }
}
