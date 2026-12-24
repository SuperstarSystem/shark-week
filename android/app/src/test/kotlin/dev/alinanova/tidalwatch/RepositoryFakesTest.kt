package dev.alinanova.tidalwatch

import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The fakes of :core can be used from the tests of this module, as the screens' tests will. */
class RepositoryFakesTest {
  @Test
  fun aFakeRepositoryKeepsWhatItIsTold() = runBlocking {
    val repo = FakeLogRepository()
    val start = LocalDate.parse("2026-03-01")

    repo.addStart(start)

    assertEquals(listOf(start), repo.history.first().starts)
  }
}
