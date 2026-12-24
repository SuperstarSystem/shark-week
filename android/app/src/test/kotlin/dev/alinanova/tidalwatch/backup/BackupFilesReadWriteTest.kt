package dev.alinanova.tidalwatch.backup

import android.net.Uri
import dev.alinanova.tidalwatch.core.backup.MAX_BACKUP_BYTES
import java.io.InputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BackupFilesReadWriteTest {
  private val app = RuntimeEnvironment.getApplication()
  private val files = BackupFiles(app, Dispatchers.Unconfined)
  private lateinit var provider: FakeDocumentsProvider

  @Before
  fun install() {
    provider = FakeDocumentsProvider.install()
  }

  private fun read(document: Uri) = runBlocking { files.read(document) }

  private fun write(document: Uri, text: String) = runBlocking { files.write(document, text) }

  private fun textRead(document: Uri) = (read(document) as DocumentRead.Text).text

  private fun bytes(count: Int) = ByteArray(count) { 'a'.code.toByte() }

  @Test
  fun readsTheTextAsUtf8() {
    assertEquals("a note 🌊 é", textRead(provider.put("a.json", "a note 🌊 é")))
    assertEquals("", textRead(provider.put("empty.json")))
  }

  @Test
  fun aFileAtTheLimitIsReadAndOneByteMoreIsNot() {
    for (reportsSize in listOf(true, false)) {
      provider.reportsSize = reportsSize

      assertEquals(
          MAX_BACKUP_BYTES,
          textRead(provider.put("at.json", bytes(MAX_BACKUP_BYTES))).length,
      )
      val over = provider.put("over.json", bytes(MAX_BACKUP_BYTES + 1))
      assertEquals(DocumentRead.TooBig, read(over))
    }
  }

  @Test
  fun aReportedSizeOverTheLimitIsRefusedWithoutReading() {
    val over = provider.put("over.json", bytes(MAX_BACKUP_BYTES + 1))

    assertEquals(DocumentRead.TooBig, read(over))
    assertEquals(0, provider.reads)
  }

  @Test
  fun readingStopsAtTheLimitOfAStreamThatNeverEnds() {
    provider.reportsSize = false
    val document = provider.put("endless.json")
    var taken = 0L
    shadowOf(app.contentResolver).registerInputStreamSupplier(document) {
      object : InputStream() {
        override fun read(): Int = 0.also { taken++ }

        override fun read(into: ByteArray, offset: Int, length: Int): Int = length.also {
          taken += it
        }
      }
    }

    assertEquals(DocumentRead.TooBig, read(document))
    assertEquals(MAX_BACKUP_BYTES + 1L, taken)
  }

  @Test
  fun everyFailureOfAProviderIsUnreadable() {
    val document = provider.put("a.json", "text")

    provider.refusesReads = true
    assertEquals(DocumentRead.Unreadable, read(document))
    provider.refusesReads = false

    val crashes = listOf(SecurityException(), IllegalArgumentException(), NullPointerException())
    for (crash in crashes) {
      provider.crash = crash
      assertEquals(DocumentRead.Unreadable, read(document))
    }
    provider.crash = null

    provider.gone = true
    assertEquals(DocumentRead.Unreadable, read(document))
    assertEquals(DocumentRead.Unreadable, read(Uri.parse("content://no.such.provider/document/1")))
  }

  @Test(expected = CancellationException::class)
  fun cancellationIsNotTakenForAFailure() {
    val document = provider.put("a.json", "text")
    provider.crash = CancellationException()

    read(document)
  }

  @Test
  fun writesTheWholeTextOverALongerOne() {
    val document = provider.put("a.json", "something much longer than the new text")

    assertTrue(write(document, "new 🌊"))
    assertEquals("new 🌊", provider.textOf(document))
  }

  @Test
  fun aFailedSaveLeavesAFileThatHeldSomethingAsItWas() {
    val document = provider.put("a.json", "the old backup")
    provider.failWrites(document, afterBytes = 3)

    assertFalse(write(document, "the new backup"))
    assertEquals("the old backup", provider.textOf(document))
  }

  @Test
  fun aFailedCloseIsAFailedSave() {
    val document = provider.put("a.json", "the old backup")
    provider.failCloses(document)

    assertFalse(write(document, "the new backup"))
    assertEquals("the old backup", provider.textOf(document))
  }

  @Test
  fun aSaveThatCannotOpenLeavesTheFile() {
    val document = provider.put("a.json", "the old backup")
    provider.refusesWrites = true

    assertFalse(write(document, "the new backup"))
    assertEquals("the old backup", provider.textOf(document))
  }

  @Test
  fun aHalfWrittenNewFileIsDeleted() {
    val document = provider.put("new.json")
    provider.failWrites(document, afterBytes = 3)

    assertFalse(write(document, "the new backup"))
    assertFalse(provider.exists(document))
  }

  @Test
  fun aHalfFileThatCannotBeDeletedIsStillAFailure() {
    val document = provider.put("new.json")
    provider.failWrites(document, afterBytes = 3)
    provider.refusesDeletes = true

    assertFalse(write(document, "the new backup"))
    assertTrue(provider.exists(document))
  }

  @Test
  fun aFileThatCouldNotBeReadIsNotTouched() {
    for (reportsSize in listOf(true, false)) {
      provider.reportsSize = reportsSize
      val document = provider.put("a.json", "the old backup")
      provider.refusesReads = true
      provider.failWrites(document, afterBytes = 3)

      assertFalse(write(document, "the new backup"))
      assertEquals("the old backup", provider.textOf(document))
    }
  }

  @Test
  fun aFileThatCannotBeReadButIsSaidToBeEmptyIsWritten() {
    val document = provider.put("new.json")
    val failing = provider.put("failing.json")
    provider.refusesReads = true
    provider.failWrites(failing, afterBytes = 3)

    assertTrue(write(document, "the new backup"))
    assertEquals("the new backup", provider.textOf(document))
    assertFalse(write(failing, "the new backup"))
    assertFalse(provider.exists(failing))
  }

  @Test
  fun aNewFileWithNoReportedSizeThatReadsAsEmptyIsWritten() {
    provider.reportsSize = false
    val document = provider.put("new.json")

    assertTrue(write(document, "the new backup"))
    assertEquals("the new backup", provider.textOf(document))
  }

  @Test
  fun aFileTooBigToKeepACopyOfIsNotTouched() {
    val old = bytes(MAX_BACKUP_BYTES + 1)
    for (reportsSize in listOf(true, false)) {
      provider.reportsSize = reportsSize
      val document = provider.put("big.json", old)

      assertFalse(write(document, "the new backup"))
      assertArrayEquals(old, provider.contentsOf(document))
    }
  }

  @Test
  fun aCancelledSaveLeavesTheFileAsItWas() = runBlocking {
    val old = provider.put("a.json", "the old backup")
    val new = provider.put("new.json")
    for (document in listOf(old, new)) {
      val job = Job()
      // The write is cancelled while the provider is still taking it.
      provider.failWrites(document, afterBytes = 3, onFailure = { job.cancel() })

      val saving = async(job) { files.write(document, "the new backup") }

      assertTrue(runCatching { saving.await() }.exceptionOrNull() is CancellationException)
    }
    assertEquals("the old backup", provider.textOf(old))
    assertFalse(provider.exists(new))
  }
}
