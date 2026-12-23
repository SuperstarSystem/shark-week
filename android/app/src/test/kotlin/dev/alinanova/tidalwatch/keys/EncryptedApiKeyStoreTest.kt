package dev.alinanova.tidalwatch.keys

import dev.alinanova.tidalwatch.R
import java.io.File
import java.io.IOException
import java.security.KeyStoreException
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.xmlpull.v1.XmlPullParser

private const val KEY = "not-a-real-key-MARKER-7f3a9c"
private const val OTHER = "not-a-real-key-either"

@RunWith(RobolectricTestRunner::class)
class EncryptedApiKeyStoreTest {
  private val context = RuntimeEnvironment.getApplication()
  private val secretKeys = SoftwareSecretKeys()
  private val file = File(context.noBackupFilesDir, KEY_FILE_NAME)
  private val temporary = File(context.noBackupFilesDir, KEY_TEMPORARY_FILE_NAME)

  /** A new one reads what an earlier one left, as after a restart. */
  private fun store() = EncryptedApiKeyStore(context, secretKeys, Dispatchers.IO)

  private fun assertNoKey(why: String) = runBlocking {
    assertNull(why, store().read())
    assertFalse(why, store().hasKey.first())
  }

  private fun assertSavingWorksAgain(why: String) = runBlocking {
    store().save(OTHER)
    assertEquals(why, OTHER, store().read())
    assertTrue(why, store().hasKey.first())
  }

  @Test
  fun `the key is back after a restart`() = runBlocking {
    store().save(KEY)

    assertEquals(KEY, store().read())
    assertTrue(store().hasKey.first())
  }

  @Test
  fun `making the store touches no file and no secret key`() {
    file.writeBytes(byteArrayOf(1))
    temporary.writeBytes(byteArrayOf(2))

    store()

    assertEquals(0, secretKeys.created)
    assertTrue(file.exists() && temporary.exists())
  }

  @Test
  fun `a caller whose own thread is busy holds up nobody`() {
    val store = store()
    // Runs a caller up to its first wait and never comes back to it.
    val busy =
        object : CoroutineDispatcher() {
          override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
        }
    CoroutineScope(busy).launch(start = CoroutineStart.UNDISPATCHED) { store.read() }

    runBlocking { withTimeout(10.seconds) { store.save(KEY) } }

    assertTrue(file.exists())
  }

  @Test
  fun `each save has a new IV and keeps the secret key`() = runBlocking {
    store().save(KEY)
    val first = file.readBytes()
    store().save(KEY)

    assertNotEquals(first.toList().subList(1, 13), file.readBytes().toList().subList(1, 13))
    assertEquals(1, secretKeys.created)
  }

  @Test
  fun `a damaged file reads as no key and can be saved over`() = runBlocking {
    store().save(KEY)
    val whole = file.readBytes()
    fun flipped(at: Int) = whole.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }
    val damaged =
        mapOf(
            "empty" to byteArrayOf(),
            "the version alone" to whole.copyOf(1),
            "cut inside the IV" to whole.copyOf(8),
            "cut after the IV" to whole.copyOf(13),
            "cut inside the ciphertext" to whole.copyOf(whole.size - 1),
            "garbage" to ByteArray(64) { it.toByte() },
            "an unknown version" to flipped(0),
            "a changed IV" to flipped(1),
            "a changed tag" to flipped(whole.lastIndex),
        )
    for ((name, bytes) in damaged) {
      file.writeBytes(bytes)

      assertNoKey(name)
      assertSavingWorksAgain(name)
    }
  }

  @Test
  fun `a lost secret key reads as no key and is made anew`() = runBlocking {
    store().save(KEY)
    secretKeys.lose()

    assertNoKey("lost")
    assertSavingWorksAgain("lost")
    assertEquals(2, secretKeys.created)
  }

  @Test
  fun `an invalidated secret key reads as no key and is made anew`() = runBlocking {
    store().save(KEY)
    secretKeys.invalidate()

    assertNoKey("invalidated")
    assertSavingWorksAgain("invalidated")
    assertEquals(2, secretKeys.created)
  }

  @Test
  fun `a save that cannot make a secret key fails without trying again and again`() {
    secretKeys.createFailure = KeyStoreException("no keystore")

    assertThrows(KeyStoreException::class.java) { runBlocking { store().save(KEY) } }

    assertNoKey("nothing was saved")
    assertFalse(file.exists() || temporary.exists())
  }

  @Test
  fun `a save cut short before the rename leaves the old key`() = runBlocking {
    store().save(OTHER)
    val cutShort =
        EncryptedApiKeyStore(context, secretKeys, Dispatchers.IO) { from, _ ->
          assertTrue(from.length() > 0)
          throw IOException("cut short")
        }

    assertThrows(IOException::class.java) { runBlocking { cutShort.save(KEY) } }

    assertEquals(OTHER, store().read())
    assertFalse(temporary.exists())
  }

  @Test
  fun `what a killed save left behind is ignored and then removed`() = runBlocking {
    store().save(KEY)
    temporary.writeBytes(byteArrayOf(1, 2, 3))

    assertEquals(KEY, store().read())
    store().remove()

    assertFalse(temporary.exists())
  }

  @Test
  fun `remove deletes the file and the secret key`() = runBlocking {
    store().save(KEY)
    store().remove()

    assertFalse(file.exists() || temporary.exists())
    assertNull(secretKeys.get())
    assertEquals(1, secretKeys.deleted)
  }

  @Test
  fun `remove still deletes the file when the secret key cannot be deleted`() = runBlocking {
    store().save(KEY)
    secretKeys.deleteFailure = KeyStoreException("stuck")

    assertThrows(KeyStoreException::class.java) { runBlocking { store().remove() } }

    assertFalse(file.exists())
  }

  @Test
  fun `remove still deletes the secret key when the file cannot be deleted`() {
    // A folder with something in it, where the file should be, cannot be deleted.
    check(File(file, "inside").mkdirs())

    assertThrows(IOException::class.java) { runBlocking { store().remove() } }

    assertEquals(1, secretKeys.deleted)
  }

  @Test
  fun `the key is in no file of the app in readable form`() = runBlocking {
    store().save(KEY)
    val data = context.dataDir
    assertTrue(file.canonicalPath.startsWith(data.canonicalPath))
    val files = data.walk().filter { it.isFile }.toList()
    assertTrue(file.canonicalFile in files.map { it.canonicalFile })

    val forms = listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)
    for (found in files) {
      // Latin-1 maps every byte to one character, so this looks for the bytes themselves.
      val content = found.readBytes().toString(Charsets.ISO_8859_1)
      for (form in forms) {
        val marker = KEY.toByteArray(form).toString(Charsets.ISO_8859_1)
        assertFalse("$found holds the key as $form", marker in content)
      }
    }
  }

  @Test
  fun `the file is where no backup looks`() = runBlocking {
    store().save(KEY)

    assertEquals(context.noBackupFilesDir, file.parentFile)
    val backedUp =
        listOf(context.filesDir, context.cacheDir, context.getDatabasePath("any").parentFile!!)
    for (folder in backedUp) {
      assertFalse("$folder", file.canonicalPath.startsWith(folder.canonicalPath + File.separator))
    }
    // Android leaves the folder out by itself, and no rule asks for anything by name.
    for (rules in listOf(R.xml.data_extraction_rules, R.xml.full_backup_content)) {
      val parser = context.resources.getXml(rules)
      val tags = buildList {
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
          if (parser.eventType == XmlPullParser.START_TAG) add(parser.name)
        }
      }
      assertTrue(tags.isNotEmpty())
      assertFalse("include" in tags)
    }
  }

  @Test
  fun `no failure and no toString holds the key`() = runBlocking {
    val failing =
        EncryptedApiKeyStore(context, secretKeys, Dispatchers.IO) { _, _ ->
          throw IOException("cut short")
        }
    val failures = mutableListOf(runCatching { failing.save(KEY) }.exceptionOrNull())
    secretKeys.lose()
    secretKeys.createFailure = KeyStoreException("no keystore")
    failures += runCatching { store().save(KEY) }.exceptionOrNull()
    secretKeys.createFailure = null
    store().save(KEY)
    secretKeys.deleteFailure = KeyStoreException("stuck")
    failures += runCatching { store().remove() }.exceptionOrNull()

    assertEquals(3, failures.filterNotNull().size)
    for (failure in failures.filterNotNull()) {
      assertFalse(KEY in failure.stackTraceToString())
    }
    for (shown in listOf(store(), KeystoreSecretKeys())) {
      assertFalse(KEY in shown.toString())
    }
  }
}
