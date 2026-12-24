package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.repo.ApiKeyStore
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.ui.common.Failure
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val NOTHING = TipsState(hasKey = false, busy = false, tips = "", sentence = null)

/** "Remove key" and "Delete everything", above all with a request under way. */
@RunWith(RobolectricTestRunner::class)
class TipsRemovalTest {
  private suspend fun TipsBench.assertGone(openedOn: LocalDate?) {
    assertEquals(NOTHING, state())
    assertNull(keys.read())
    assertEquals("", kept().tips)
    assertEquals(openedOn, kept().openedOn)
  }

  private fun TipsBench.remove() {
    tips.removeKey()
    settle()
  }

  @Test
  fun `removing the key clears the tips, keeps the day and turns opening off`() = bench {
    withKey(tipsOnOpen = true).open()
    reply("One.")

    remove()

    assertGone(openedOn = TODAY)
    assertFalse(settings.settings.first().tipsOnOpen)

    withKey(tipsOnOpen = true).open()
    assertEquals(1, client.asked.size)
  }

  @Test
  fun `an answer after the key is removed brings nothing back`() = bench {
    for (late in listOf(TipsAnswer.Tips("Late."), TipsAnswer.NotSent, TipsAnswer.Busy)) {
      withKey(tipsOnOpen = true)
      day.value = day.value.plusDays(1)
      open()

      remove()
      assertEquals(NOTHING, state())
      answer(late)

      assertGone(openedOn = day.value)
    }
  }

  @Test
  fun `an answer and a removal together leave nothing, in either order`() = bench {
    withKey().get()
    client.asked.last().answer.complete(TipsAnswer.Tips("First."))
    tips.removeKey()
    assertGone(openedOn = null)

    withKey().get()
    tips.removeKey()
    client.asked.last().answer.complete(TipsAnswer.Tips("Second."))
    assertGone(openedOn = null)
  }

  @Test
  fun `a removal before the request is made sends nothing`() = bench {
    withKey()
    tips.get()
    tips.removeKey()

    assertGone(openedOn = null)
    assertTrue(client.asked.isEmpty())
  }

  @Test
  fun `a new request can be made at once after a removal`() = bench {
    withKey().get()
    tips.removeKey()
    withKey().get()

    assertEquals(2, client.asked.size)
    assertTrue(state().busy)
  }

  @Test
  fun `delete everything leaves no tips and no day, answered before`() = bench {
    withKey(tipsOnOpen = true).open()
    reply("One.")

    deleteEverything()

    assertGone(openedOn = null)
  }

  @Test
  fun `delete everything leaves no tips and no day, answered after`() = bench {
    withKey(tipsOnOpen = true).open()

    deleteEverything()
    reply("Late.")

    assertGone(openedOn = null)
  }

  @Test
  fun `a key that cannot be removed is said, and the other steps still run`() = bench {
    withKey(tipsOnOpen = true).open()
    reply("One.")
    val stuck =
        object : ApiKeyStore by keys {
          override suspend fun remove() = throw IOException("stuck")
        }
    val failing = Tips(client, TipsStores(stuck, keys, store, logs, settings), day, writes, scope)

    failing.removeKey()
    settle()

    assertEquals(Failure.SAVE, failures.waiting.value)
    assertEquals("", kept().tips)
    assertFalse(settings.settings.first().tipsOnOpen)
  }

  @Test
  fun `delete clears the tips even when the key cannot be removed, and says so`() = bench {
    withKey().get()
    reply("One.")
    val stuck =
        object : ApiKeyStore by keys {
          override suspend fun remove() = throw IOException("stuck")
        }
    val failing = Tips(client, TipsStores(stuck, keys, store, logs, settings), day, writes, scope)

    val failure = runCatching { failing.delete() }.exceptionOrNull()

    assertTrue(failure is IOException)
    assertEquals("", kept().tips)
  }
}
