package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DayLogTest {
  private fun logWith(flow: FlowLevel?) =
      DayLog(date = LocalDate.of(2001, 3, 5), flow = flow, symptoms = emptyList(), note = "")

  @Test
  fun hasFlowForEveryFlowButNone() {
    for (flow in listOf(FlowLevel.SPOTTING, FlowLevel.LIGHT, FlowLevel.MEDIUM, FlowLevel.HEAVY)) {
      assertTrue(logWith(flow).hasFlow, flow.key)
    }
  }

  @Test
  fun hasNoFlowWhenNoneOrNotLogged() {
    assertFalse(logWith(FlowLevel.NONE).hasFlow)
    assertFalse(logWith(null).hasFlow)
  }
}
