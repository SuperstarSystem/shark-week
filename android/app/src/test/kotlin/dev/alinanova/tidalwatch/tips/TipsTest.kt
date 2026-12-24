package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.repo.ApiKeyStore
import dev.alinanova.tidalwatch.core.tips.TipsSentence
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.core.tips.buildSummary
import dev.alinanova.tidalwatch.core.tips.tipsRequestText
import dev.alinanova.tidalwatch.ui.common.Failure
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "Get tips" and "More tips". */
@RunWith(RobolectricTestRunner::class)
class TipsTest {
  private suspend fun TipsBench.summary() =
      buildSummary(logs.history.first(), settings.settings.first(), TODAY)

  @Test
  fun `get asks once and shows the answer`() = bench {
    withKey().get()

    assertEquals(TipsState(true, busy = true, "", null), state())
    assertEquals(summary(), client.asked.single().text)
    assertEquals(MARKER_KEY, client.asked.single().key)

    reply("Rest a little.")

    assertEquals(TipsState(true, busy = false, "Rest a little.", null), state())
  }

  @Test
  fun `more sends what is showing and adds under it`() = bench {
    withKey().get()
    reply("One.")
    get()

    assertEquals(tipsRequestText(summary(), "One."), client.asked.last().text)

    reply("Two.")

    assertEquals("One.\n\nTwo.", state().tips)
  }

  @Test
  fun `each answer has its sentence and keeps the earlier tips`() = bench {
    withKey().get()
    reply("One.")
    val sentences =
        mapOf(
            TipsAnswer.WrongKey to TipsSentence.WRONG_KEY,
            TipsAnswer.Busy to TipsSentence.BUSY,
            TipsAnswer.Failed(connection = false) to TipsSentence.WENT_WRONG,
            TipsAnswer.NoSuchModel to TipsSentence.NO_SUCH_MODEL,
            TipsAnswer.Failed(connection = true) to TipsSentence.NOT_REACHED,
            TipsAnswer.Declined to TipsSentence.NO_TIPS,
            TipsAnswer.NotSent to TipsSentence.NOT_REACHED,
        )
    for ((answer, sentence) in sentences) {
      get()
      assertNull("$answer", state().sentence)

      answer(answer)

      assertEquals("$answer", TipsState(true, false, "One.", sentence), state())
    }
  }

  @Test
  fun `there is one request at a time`() = bench {
    withKey(tipsOnOpen = true)
    tips.get()
    tips.get()
    tips.onOpened()
    settle()
    get()

    assertEquals(1, client.asked.size)
    assertNull(kept().openedOn)

    reply("One.")
    open()
    get()

    assertEquals(2, client.asked.size)
  }

  @Test
  fun `without a key nothing is sent`() = bench {
    get()

    assertTrue(client.asked.isEmpty())
    assertEquals(TipsState(false, false, "", null), state())
  }

  @Test
  fun `what was saved just before the tap is in what is sent`() = bench {
    withKey()
    logs.saveDay(DayLog(TODAY, null, emptyList(), "a made-up note"))

    writes.write { settings.update { it.copy(includeNotes = true) } }
    get()

    assertTrue("a made-up note" in client.asked.single().text)
  }

  @Test
  fun `tips and the sentence are gone the next day`() = bench {
    withKey().get()
    reply("One.")
    get()
    answer(TipsAnswer.Busy)

    day.value = TODAY.plusDays(1)

    assertEquals(TipsState(true, false, "", null), state())
    get()
    assertFalse("One." in client.asked.last().text)
  }

  @Test
  fun `the first tips of a new day do not go under yesterday's`() = bench {
    withKey().get()
    reply("One.")
    day.value = TODAY.plusDays(1)
    get()

    reply("Two.")

    assertEquals("Two.", state().tips)
  }

  @Test
  fun `an answer that comes after midnight is kept for the new day`() = bench {
    withKey().get()
    day.value = TODAY.plusDays(1)

    reply("One.")

    assertEquals("One.", state().tips)
    assertEquals(TODAY.plusDays(1), kept().date)
  }

  @Test
  fun `a tips file that could not be read is looked at again`() = bench {
    withKey()
    val file = File(context.noBackupFilesDir, TIPS_FILE_NAME)
    check(file.mkdirs())
    var shown: String? = null
    scope.launch { tips.state.collect { shown = it.tips } }
    delay(100.milliseconds)
    assertEquals("", shown)

    check(file.delete())
    store.keep(TODAY, "One.")
    delay(5.seconds)

    assertEquals("One.", shown)
  }

  @Test
  fun `a store that fails while keeping is only a failure`() = bench {
    withKey().get()
    // The store writes through this file, so it cannot write any more.
    check(File(context.noBackupFilesDir, "$TIPS_FILE_NAME.tmp/inside").mkdirs())

    reply("One.")

    assertEquals(TipsState(true, false, "", TipsSentence.WENT_WRONG), state())
  }

  @Test
  fun `a store that fails before the request sends nothing`() = bench {
    withKey()
    settings.broken = true

    get()

    assertTrue(client.asked.isEmpty())
    assertEquals(TipsState(true, false, "", TipsSentence.WENT_WRONG), state())
  }

  @Test
  fun `a client that throws leaves nothing stuck`() = bench {
    withKey()
    for (failure in listOf(IllegalStateException(), CancellationException())) {
      client.arrived = { throw failure }

      get()

      assertEquals(TipsState(true, false, "", TipsSentence.WENT_WRONG), state())
    }
    assertEquals(2, client.asked.size)
  }

  @Test
  fun `saving trims and ignores a blank field`() = bench {
    tips.saveKey("   ")
    settle()
    assertNull(keys.read())

    tips.saveKey("  $MARKER_KEY\n")
    settle()
    assertEquals(MARKER_KEY, keys.read())
  }

  @Test
  fun `a key that cannot be saved is said, and nothing follows`() = bench {
    val stuck =
        object : ApiKeyStore by keys {
          override suspend fun save(key: String) = throw IOException("stuck")
        }
    val failing = Tips(client, TipsStores(stuck, keys, store, logs, settings), day, writes, scope)
    var saved = false

    failing.saveKey(MARKER_KEY) { saved = true }
    settle()

    assertEquals(Failure.SAVE, failures.waiting.value)
    assertFalse(saved)
  }

  @Test
  fun `nothing printed holds the key or the text`() = bench {
    withKey().get()
    reply("One.")

    val stores = TipsStores(keys, keys, store, logs, settings)
    val question = checkNotNull(stores.tapQuestion(TODAY))
    for (shown in listOf(tips, store, stores, question, state(), kept())) {
      assertFalse(MARKER_KEY in shown.toString())
      assertFalse("Today:" in shown.toString())
    }
    assertFalse("One." in kept().toString())
  }
}
