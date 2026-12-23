package dev.alinanova.tidalwatch.ui.common

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Assert.assertEquals
import org.junit.Test

class SplashesTest {
  private val time = TestTimeSource()
  private val splashes = Splashes(time)

  @Test
  fun `there is no splash before one is asked for`() {
    assertEquals(0, splashes.count.value)
  }

  @Test
  fun `at most one splash in 5 seconds`() {
    splashes.show()
    splashes.show()
    time += 5.seconds - 1.milliseconds
    splashes.show()
    assertEquals(1, splashes.count.value)

    time += 1.milliseconds
    splashes.show()
    assertEquals(2, splashes.count.value)
  }

  @Test
  fun `a splash that was left out does not start the 5 seconds again`() {
    splashes.show()
    time += 4.seconds
    splashes.show()
    time += 1.seconds
    splashes.show()

    assertEquals(2, splashes.count.value)
  }
}
