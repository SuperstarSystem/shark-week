package dev.alinanova.tidalwatch.di

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OpeningTest {
  @Test
  fun `finishing comes first and once, and onOpened once for each coming to the front`() = runTest {
    val order = mutableListOf<String>()
    val front = MutableSharedFlow<Unit>()
    lateinit var opening: Opening
    opening =
        Opening(
            backgroundScope,
            finish = {
              delay(1000)
              order += "finished, opened ${opening.opened.value}"
            },
            onOpened = { order += "onOpened, opened ${opening.opened.value}" },
        )
    backgroundScope.launch { opening.follow(front) }
    runCurrent()
    assertEquals(emptyList<String>(), order)

    repeat(2) {
      launch { front.emit(Unit) }
      advanceTimeBy(2000)
      runCurrent()
    }
    opening.finishFirst()

    assertEquals(
        listOf("finished, opened false", "onOpened, opened true", "onOpened, opened true"),
        order,
    )
  }
}
