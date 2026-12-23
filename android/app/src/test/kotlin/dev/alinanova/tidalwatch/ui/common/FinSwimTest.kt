package dev.alinanova.tidalwatch.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinSwimTest {
  @Test
  fun `the keyframes of the web app`() {
    assertEquals(SwimFrame(0f, 0f, 22f, 0f), finSwim(0f))
    assertEquals(SwimFrame(0.14f, 0f, 0f, 1f), finSwim(0.15f))
    assertEquals(SwimFrame(1f, 70f, 4f, 0f), finSwim(1f))
  }

  @Test
  fun `it is solid between 15 and 85 percent, and moving all the while`() {
    assertEquals(1f, finSwim(0.5f).alpha)
    assertEquals(1f, finSwim(0.85f).alpha)
    assertTrue(finSwim(0.5f).screens < finSwim(0.85f).screens)
    assertTrue(finSwim(0.9f).alpha in 0.01f..0.99f)
  }
}
