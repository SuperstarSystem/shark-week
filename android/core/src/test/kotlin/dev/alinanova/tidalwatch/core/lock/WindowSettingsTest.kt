package dev.alinanova.tidalwatch.core.lock

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WindowSettingsTest {
  private val secure = WindowSettings(secure = true, recentsPicture = false)
  private val noPicture = WindowSettings(secure = false, recentsPicture = false)
  private val open = WindowSettings(secure = false, recentsPicture = true)

  @Test
  fun eachCombinationOfTheThree() {
    assertEquals(open, windowSettings(lockOn = false, hideOn = false, onLockScreen = false))
    assertEquals(noPicture, windowSettings(lockOn = true, hideOn = false, onLockScreen = false))
    assertEquals(secure, windowSettings(lockOn = false, hideOn = true, onLockScreen = false))
    assertEquals(secure, windowSettings(lockOn = false, hideOn = false, onLockScreen = true))
    assertEquals(secure, windowSettings(lockOn = true, hideOn = true, onLockScreen = false))
    assertEquals(secure, windowSettings(lockOn = true, hideOn = false, onLockScreen = true))
    assertEquals(secure, windowSettings(lockOn = false, hideOn = true, onLockScreen = true))
    assertEquals(secure, windowSettings(lockOn = true, hideOn = true, onLockScreen = true))
  }
}
