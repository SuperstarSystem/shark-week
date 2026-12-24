package dev.alinanova.tidalwatch.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChoiceKeysTest {
  @Test
  fun checkinModesAreFoundByTheirKeys() {
    assertEquals(CheckinMode.entries, CheckinMode.entries.map { CheckinMode.fromKey(it.key) })
    assertEquals(null, CheckinMode.fromKey("Off"))
  }

  @Test
  fun themesAreFoundByTheirKeys() {
    assertEquals(ThemeName.entries, ThemeName.entries.map { ThemeName.fromKey(it.key) })
    assertEquals(null, ThemeName.fromKey("Classic"))
  }

  @Test
  fun onlyThisAppHasTheWallpaperTheme() {
    assertEquals("wallpaper", ThemeName.WALLPAPER.key)
    assertEquals("Match my wallpaper", ThemeName.WALLPAPER.label)
  }

  @Test
  fun theDefaultModelIsTheFirstOfTheWebAppsThree() {
    assertEquals("claude-opus-5-5", DEFAULT_TIPS_MODEL)
    assertEquals(DEFAULT_TIPS_MODEL, WEB_APP_MODELS.first())
    assertEquals(DEFAULT_TIPS_MODEL, Settings().tipsModel)
  }
}
