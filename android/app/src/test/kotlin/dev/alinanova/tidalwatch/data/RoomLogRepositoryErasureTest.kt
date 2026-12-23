package dev.alinanova.tidalwatch.data

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val MARKER = "xyzzy-own-words"
private val FIRST_DAY = LocalDate.of(2026, 3, 1)

/** Enough days to fill more than one page of the file. */
private val MARKED =
    (0L until 200)
        .map { FIRST_DAY.plusDays(it) }
        .let { days ->
          History(
              sharkWeeks = listOf(SharkWeek(FIRST_DAY, null)),
              logs =
                  days
                      .map {
                        DayLog(it, FlowLevel.LIGHT, listOf("$MARKER symptom"), "$MARKER note")
                      }
                      .associateBy { it.date },
              notStart = setOf(FIRST_DAY),
          )
        }

private val OTHER =
    History(logs = mapOf(FIRST_DAY to DayLog(FIRST_DAY, null, listOf("tired"), "other")))

/** What is left of replaced and deleted rows in the bytes of the database's files. */
@RunWith(RobolectricTestRunner::class)
class RoomLogRepositoryErasureTest {
  private val file = RuntimeEnvironment.getApplication().getDatabasePath(DATABASE_NAME)

  private fun filesWithMarker() =
      checkNotNull(file.parentFile?.listFiles())
          .filter { it.name.startsWith(DATABASE_NAME) }
          .filter { MARKER in it.readBytes().toString(Charsets.ISO_8859_1) }
          .map { it.name }

  /**
   * Writes [MARKED], then runs [remove] while the history is being collected. With [restart] the
   * database is closed in between, so that the old rows are in the main file and not only the log.
   */
  private fun assertNothingLeft(
      restart: Boolean,
      after: History,
      remove: suspend (RoomLogRepository) -> Unit,
  ) = runBlocking {
    if (restart) withDatabase { RoomLogRepository(it).replaceAll(MARKED) }
    withDatabase { database ->
      val repo = RoomLogRepository(database)
      if (!restart) repo.replaceAll(MARKED)
      val seen = MutableStateFlow<History?>(null)
      val collector = launch(Dispatchers.Default) { repo.history.collect { seen.value = it } }
      try {
        withTimeout(30_000) { seen.first { it == MARKED } }
        assertTrue(filesWithMarker().isNotEmpty())

        remove(repo)

        // While the database is still open: closing it would tidy the files by itself.
        assertEquals(emptyList<String>(), filesWithMarker())
        withTimeout(30_000) { seen.first { it == after } }
      } finally {
        collector.cancelAndJoin()
      }
    }
  }

  @Test
  fun `deleting everything leaves no words in the files, in one session`() {
    assertNothingLeft(restart = false, History()) { it.deleteEverything() }
  }

  @Test
  fun `deleting everything leaves no words in the files, after a restart`() {
    assertNothingLeft(restart = true, History()) { it.deleteEverything() }
  }

  @Test
  fun `replacing everything leaves no old words in the files, in one session`() {
    assertNothingLeft(restart = false, OTHER) { it.replaceAll(OTHER) }
  }

  @Test
  fun `replacing everything leaves no old words in the files, after a restart`() {
    assertNothingLeft(restart = true, OTHER) { it.replaceAll(OTHER) }
  }
}
