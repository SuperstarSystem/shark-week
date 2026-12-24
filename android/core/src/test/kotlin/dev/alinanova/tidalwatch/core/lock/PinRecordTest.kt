package dev.alinanova.tidalwatch.core.lock

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PinRecordTest {
  @Test
  fun showsNoContentAsText() {
    val record = PinRecord(salt = "c2FsdA==", rounds = 600_000, keyedHash = "aGFzaA==")

    assertEquals("PinRecord", record.toString())
  }
}
