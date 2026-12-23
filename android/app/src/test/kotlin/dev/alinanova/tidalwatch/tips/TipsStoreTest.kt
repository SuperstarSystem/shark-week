package dev.alinanova.tidalwatch.tips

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
  fun `a damaged file reads as empty and clearing writes over it`() {
    val damaged =
        listOf("", "not json", "{\"tips\":\"One.\"", "{\"date\":\"never\",\"tips\":\"One.\"}")
    for (text in damaged) {
      for (clear in listOf<suspend (TipsStore) -> Unit>({ it.clear() }, { it.clearTips() })) {
        file.writeText(text)

        assertEquals(text, KeptTips(), read())
        withStore { clear(it) }

        assertFalse(text, "One." in file.readText())
      }
    }
  }
}
