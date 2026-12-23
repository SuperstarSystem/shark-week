package dev.alinanova.tidalwatch.data

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val DAY = LocalDate.of(2026, 3, 1)

/** How many emissions of each of the two histories must be seen, over at least [WRITES] writes. */
private const val ENOUGH = 100
private const val WRITES = 200
private const val READERS = 3

/** A history that differs from the one of another [tag] in all four tables. */
private fun history(tag: Int): History {
  val days = (0L until 60).map { DAY.plusDays(it) }
  return History(
      sharkWeeks = days.map { SharkWeek(it, it.plusDays(tag.toLong())) },
      logs =
          days
              .map { DayLog(it, FlowLevel.entries[tag], listOf("a$tag", "b$tag"), "note $tag") }
              .associateBy { it.date },
      notStart = days.map { it.plusYears(tag.toLong()) }.toSet(),
  )
}

@RunWith(RobolectricTestRunner::class)
class RoomLogRepositoryConcurrencyTest {
  @Test
  fun `every emission is one whole history while replacements alternate`() = runBlocking {
    withDatabase { database ->
      val repo = RoomLogRepository(database)
      val one = history(1)
      val two = history(2)
      repo.replaceAll(one)
      val ones = AtomicInteger()
      val twos = AtomicInteger()
      val mixed = AtomicBoolean()
      fun see(seen: History) {
        when (seen) {
          one -> ones.incrementAndGet()
          two -> twos.incrementAndGet()
          else -> mixed.set(true)
        }
      }
      val collector = launch(Dispatchers.Default) { repo.history.collect(::see) }
      // A collector reads right after a write, far from the next one. These readers start at any
      // moment, so that writes land in the middle of their reading.
      val readers =
          List(READERS) { launch(Dispatchers.Default) { while (true) see(repo.history.first()) } }
      val writes = AtomicInteger()
      val writer =
          launch(Dispatchers.Default) {
            while (true) {
              repo.replaceAll(if (writes.incrementAndGet() % 2 == 0) one else two)
            }
          }

      fun seenEnough() = minOf(ones.get(), twos.get()) >= ENOUGH && writes.get() >= WRITES
      withTimeout(120_000) { while (!mixed.get() && !seenEnough()) delay(10) }
      (readers + writer + collector).forEach { it.cancelAndJoin() }

      assertEquals("an emission mixed two states", false, mixed.get())
    }
  }

  @Test
  fun `changes made to one day at the same time are all kept`() = runBlocking {
    withDatabase { database ->
      val repo = RoomLogRepository(database)
      // More than the threads that Room works on, with a collector reading meanwhile.
      val symptoms = (1..100).map { "symptom $it" }
      val collector = launch(Dispatchers.Default) { repo.history.collect {} }

      withTimeout(120_000) {
        symptoms
            .map { symptom ->
              launch(Dispatchers.Default) {
                repo.updateDay(DAY) {
                  val before = it ?: DayLog(DAY, null, emptyList(), "")
                  before.copy(symptoms = before.symptoms + symptom)
                }
              }
            }
            .forEach { it.join() }
      }
      collector.cancelAndJoin()

      assertEquals(symptoms.toSet(), repo.history.first().logs.getValue(DAY).symptoms.toSet())
    }
  }
}
