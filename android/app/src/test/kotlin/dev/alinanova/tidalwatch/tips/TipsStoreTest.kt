package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.tips.ModelChoice
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TipsStoreTest {
  private val context = RuntimeEnvironment.getApplication()
  private val file = File(context.noBackupFilesDir, TIPS_FILE_NAME)

  /** Each call is as a new start of the app. */
  private fun <R> withStore(block: suspend (TipsStore) -> R): R = runBlocking {
    val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    try {
      block(TipsStore(context, scope))
    } finally {
      scope.coroutineContext.job.cancelAndJoin()
    }
  }

  private fun read() = withStore { it.kept.first() }

  @Test
  fun `making the store opens no file`() {
    withStore {}

    assertFalse(file.exists())
  }

  @Test
  fun `tips and the day are back after a restart, from the no-backup folder`() {
    withStore {
      it.keep(TODAY, "One.\n\n\"Two\" 🌊")
      it.markOpened(TODAY)
    }

    assertTrue(file.isFile)
    assertEquals("One.\n\n\"Two\" 🌊", read().tipsOn(TODAY))
    assertEquals("", read().tipsOn(TODAY.plusDays(1)))
    assertEquals(TODAY, read().openedOn)
  }

  @Test
  fun `each clear takes its own part, and clear takes all`() {
    val models = listOf(ModelChoice("claude-a-1", "Claude \"A\""))
    withStore {
      it.keep(TODAY, "One.")
      it.markOpened(TODAY)
      it.keepModels(models)
      it.clearTips()
    }
    assertEquals(KeptTips(openedOn = TODAY, models = models), read().copy(rewrite = 0))

    withStore {
      it.keep(TODAY, "One.")
      it.clearModels()
    }
    assertEquals(KeptTips(TODAY, "One.", openedOn = TODAY), read())

    withStore {
      it.keepModels(models)
      it.clear()
    }
    assertEquals(KeptTips(), read())
    assertFalse("claude-a-1" in file.readText())
  }

  @Test
  fun `a file from before there was a list still loads`() {
    file.writeText("""{"date":"$TODAY","tips":"One.","openedOn":"$TODAY"}""")

    assertEquals(KeptTips(TODAY, "One.", openedOn = TODAY), read())
  }

  @Test
  fun `damage to one part of the file does not take the other`() {
    val tips = """"date":"$TODAY","tips":"One.""""
    val damaged =
        listOf("7", "[7]", "[{}]", """[{"id":"Not An Id","name":"A"}]""", """[{"id":"a"}]""")
    for (models in damaged) {
      file.writeText("""{$tips,"models":$models}""")
      assertEquals(models, KeptTips(TODAY, "One."), read())
    }

    file.writeText("""{"date":"never","models":[{"id":"claude-a-1","name":"A"}]}""")
    assertEquals(KeptTips(models = listOf(ModelChoice("claude-a-1", "A"))), read())
  }

  @Test
  fun `of a longer list than is believed only the first are read`() {
    val models = List(250) { """{"id":"claude-many-$it","name":"Model $it"}""" }
    file.writeText("""{"models":${models}}""")

    assertEquals(List(200) { "claude-many-$it" }, read().models.map { it.id })
  }

  @Test
  fun `the store says nothing of what it keeps`() {
    val kept = KeptTips(TODAY, "One.", models = listOf(ModelChoice("claude-a-1", "A")))

    assertEquals("KeptTips", kept.toString())
    withStore { assertEquals("TipsStore", it.toString()) }
  }

  @Test
  fun `a damaged file reads as empty and clearing writes over it`() {
    val damaged =
        listOf("", "not json", "{\"tips\":\"One.\"", "{\"date\":\"never\",\"tips\":\"One.\"}")
    for (text in damaged) {
      for (clear in
          listOf<suspend (TipsStore) -> Unit>(
              { it.clear() },
              { it.clearTips() },
              { it.clearModels() },
          )) {
        file.writeText(text)

        assertEquals(text, KeptTips(), read())
        withStore { clear(it) }

        assertFalse(text, "One." in file.readText())
      }
    }
  }
}
