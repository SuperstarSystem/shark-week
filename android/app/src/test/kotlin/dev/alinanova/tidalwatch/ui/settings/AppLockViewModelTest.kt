package dev.alinanova.tidalwatch.ui.settings

import androidx.lifecycle.ViewModelStore
import dev.alinanova.tidalwatch.core.lock.LockCardEvent
import dev.alinanova.tidalwatch.core.lock.LockCardState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockViewModelTest {
  private val card = MutableStateFlow(LockCardState())
  private val sent = mutableListOf<LockCardEvent>()
  private val model = AppLockViewModel(card) { sent += it }

  @Test
  fun `it shows what it is given and passes on what is done`() {
    card.value = LockCardState(pinOn = true)
    model.onEvent(LockCardEvent.ChangePin)

    assertEquals(LockCardState(pinOn = true), model.state.value)
    assertEquals(listOf(LockCardEvent.ChangePin), sent)
  }

  @Test
  fun `the sheet is closed when the screens are gone`() {
    val store = ViewModelStore()
    store.put("lock", model)

    store.clear()

    assertEquals(listOf(LockCardEvent.Closed), sent)
  }
}
