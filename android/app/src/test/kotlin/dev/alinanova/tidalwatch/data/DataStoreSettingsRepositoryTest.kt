package dev.alinanova.tidalwatch.data

import dev.alinanova.tidalwatch.core.backup.settingsToJson
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.model.TipsModel
import dev.alinanova.tidalwatch.core.repo.SettingsRepositoryContract
import java.io.IOException
import java.security.InvalidKeyException
import java.time.LocalDate
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Every setting away from its default. */
private val EVERY =
    Settings(
        headsUpDays = 6,
        remindersOn = true,
        lastNotified = LocalDate.parse("2024-02-29"),
        checkin = CheckinMode.MORE,
        lastCheckin = LocalDate.parse("2025-12-31"),
        gear = listOf("tape", "binder"),
        customGear = listOf("a \"thing\"\nof two lines 🌊"),
        customSymptoms = listOf("tired", "achy"),
        tipsModel = TipsModel.HAIKU,
        includeNotes = true,
        tipsOnOpen = true,
        theme = ThemeName.KELP,
        tide = false,
    )

/** Stands in for encryption: the file holds none of the JSON as it is. */
private val SCRAMBLE =
    ByteTransform(
        encode = { bytes -> ByteArray(bytes.size) { (bytes[it].toInt() xor 0x5a).toByte() } },
        decode = { bytes -> ByteArray(bytes.size) { (bytes[it].toInt() xor 0x5a).toByte() } },
    )

private fun failingDecode(failure: () -> Exception) =
    ByteTransform(encode = { it }, decode = { throw failure() })

@RunWith(RobolectricTestRunner::class)
class DataStoreSettingsRepositoryTest {
  private val context = RuntimeEnvironment.getApplication()
  private val file = settingsFile(context)

  private suspend fun <R> withRepository(
      transform: ByteTransform = ByteTransform.NONE,
      block: suspend (DataStoreSettingsRepository) -> R,
  ): R = withSettingsStore(context, transform) { block(DataStoreSettingsRepository(it)) }

  private suspend fun read(transform: ByteTransform = ByteTransform.NONE) =
      withRepository(transform) { it.settings.first() }

  private fun put(bytes: ByteArray) {
    file.parentFile?.mkdirs()
    file.writeBytes(bytes)
  }

  @Test
  fun `there are contract cases to run`() {
    assertTrue(SettingsRepositoryContract.cases.isNotEmpty())
  }

  @Test
  fun `every setting is back after a restart`() = runBlocking {
    withRepository { it.replaceAll(EVERY) }

    assertEquals(EVERY, read())
  }

  @Test
  fun `the file holds the JSON of a backup's settings`() = runBlocking {
    withRepository { it.replaceAll(EVERY) }

    assertEquals(settingsToJson(EVERY), file.readText())
  }

  @Test
  fun `fifty changes at once are all kept`() = runBlocking {
    val added = (1..50).map { "symptom $it" }
    withRepository { repository ->
      coroutineScope {
        added.forEach { symptom ->
          launch(Dispatchers.Default) {
            repository.update { it.copy(customSymptoms = it.customSymptoms + symptom) }
          }
        }
      }
    }

    val kept = read().customSymptoms
    assertEquals(added.size, kept.size)
    assertEquals(added.toSet(), kept.toSet())
  }

  @Test
  fun `a damaged file gives the defaults and can be changed again`() = runBlocking {
    val whole = settingsToJson(EVERY).encodeToByteArray()
    val damaged =
        mapOf(
            "garbage" to byteArrayOf(0, -1, -2, 123, 7, 0),
            "empty" to byteArrayOf(),
            "truncated" to whole.copyOf(whole.size / 2),
        )
    for ((name, bytes) in damaged) {
      put(bytes)
      withRepository {
        assertEquals(name, Settings(), it.settings.first())
        it.update { settings -> settings.copy(headsUpDays = 5) }
      }
      assertEquals(name, Settings(headsUpDays = 5), read())
    }
  }

  @Test
  fun `reset writes over a file that already reads as the defaults`() = runBlocking {
    val word = "my own word"
    val whole = settingsToJson(Settings(customSymptoms = listOf(word)))
    val files =
        mapOf(
            "truncated" to whole.substring(0, whole.indexOf(word) + word.length),
            "a key this version does not know" to """{"someday":"$word"}""",
        )
    for ((name, text) in files) {
      put(text.encodeToByteArray())

      withRepository {
        assertEquals(name, Settings(), it.settings.first())
        it.reset()
        assertEquals(name, Settings(), it.settings.first())
        assertEquals(name, settingsToJson(Settings()), file.readText())
      }
    }
  }

  @Test
  fun `the transform is applied to the file and undone on reading`() = runBlocking {
    withRepository(SCRAMBLE) { it.replaceAll(EVERY) }

    val stored = file.readBytes()
    assertArrayEquals(SCRAMBLE.encode(settingsToJson(EVERY).encodeToByteArray()), stored)
    assertFalse("headsUp" in stored.decodeToString())
    assertEquals(EVERY, read(SCRAMBLE))
  }

  @Test
  fun `bytes that cannot be decoded give the defaults and can be changed again`() = runBlocking {
    val failures =
        listOf<() -> Exception>(
            { AEADBadTagException() },
            { IllegalArgumentException() },
            { java.nio.BufferUnderflowException() },
        )
    for (failure in failures) {
      put(byteArrayOf(1, 2, 3))
      withRepository(failingDecode(failure)) {
        assertEquals(Settings(), it.settings.first())
        it.update { settings -> settings.copy(tide = false) }
      }
      assertEquals(Settings(tide = false), read())
    }
  }

  @Test
  fun `a failure that is not damage leaves the file as it is`() = runBlocking {
    withRepository { it.replaceAll(EVERY) }
    val before = file.readBytes()

    withRepository(failingDecode { InvalidKeyException() }) { repository ->
      assertThrows(InvalidKeyException::class.java) {
        runBlocking { repository.settings.first() }
      }
      assertThrows(InvalidKeyException::class.java) { runBlocking { repository.reset() } }
    }

    assertArrayEquals(before, file.readBytes())
  }

  @Test
  fun `a file that cannot be read fails and is not written over`() = runBlocking {
    withRepository { it.replaceAll(EVERY) }
    val before = file.readBytes()

    check(file.setReadable(false))
    try {
      // Root reads it all the same, and then there is nothing to test.
      assumeFalse(file.canRead())
      withRepository { repository ->
        assertThrows(IOException::class.java) { runBlocking { repository.settings.first() } }
        assertThrows(IOException::class.java) {
          runBlocking { repository.update { it.copy(tide = true) } }
        }
      }
    } finally {
      check(file.setReadable(true))
    }

    assertArrayEquals(before, file.readBytes())
    assertEquals(EVERY, read())
  }
}
