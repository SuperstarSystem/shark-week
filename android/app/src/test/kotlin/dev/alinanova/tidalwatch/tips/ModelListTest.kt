package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import dev.alinanova.tidalwatch.core.repo.ApiKeyStore
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import dev.alinanova.tidalwatch.core.tips.ModelChoices
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
import dev.alinanova.tidalwatch.ui.common.Failure
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val NEW = ModelChoice(DEFAULT_TIPS_MODEL, "The default")
private val OTHER = ModelChoice("claude-other-1", "Another")
private val LIST = ModelsAnswer.Models(listOf(NEW, OTHER))
private const val NEW_KEY = "not-a-real-key-SECOND"

private fun TipsBench.saveKey(text: String = MARKER_KEY) {
  list.savingKey()
  tips.saveKey(text, list::keySaved)
  settle()
}

private fun TipsBench.openChooser() {
  list.open()
  settle()
}

private fun TipsBench.removeKey() {
  tips.removeKey()
  list.removeKey()
  settle()
}

private fun TipsBench.listed(answer: ModelsAnswer) {
  modelsClient.asked.last().answer.complete(answer)
  settle()
}

private suspend fun TipsBench.choices(): ModelChoices {
  settle()
  return list.choices.first()
}

private suspend fun TipsBench.sentence() = choices().sentence

/** When the list is asked for, what becomes of its answer and what the chooser then shows. */
@RunWith(RobolectricTestRunner::class)
class ModelListTest {
  @Test
  fun `settings that cannot be read are said once and not read again and again`() = bench {
    settings.broken = true
    val watching = scope.launch { list.choices.collect {} }
    pass(10.seconds)

    assertEquals(Failure.SETTINGS_READ, failures.waiting.value)
    assertEquals(1, settings.reads)
    watching.cancel()
    assertEquals(DEFAULT_TIPS_MODEL, list.choices.first().stored)
  }

  @Test
  fun `saving a key asks once, and the list is kept`() = bench {
    saveKey()

    assertEquals(listOf(MARKER_KEY), modelsClient.asked.map { it.key })
    listed(LIST)

    assertEquals(listOf(NEW, OTHER), choices().choices)
    assertEquals(listOf(NEW, OTHER), kept().models)
  }

  @Test
  fun `a blank field or a save that fails asks nothing`() = bench {
    saveKey("   ")
    val full =
        object : ApiKeyStore by keys {
          override suspend fun save(text: String) = throw IOException("made up")
        }
    val stores = TipsStores(full, keys, store, logs, settings)

    Tips(client, stores, day, writes, scope).saveKey(MARKER_KEY, list::keySaved)
    settle()

    assertTrue(modelsClient.asked.isEmpty())
  }

  @Test
  fun `opening the chooser shows the kept list at once and asks again`() = bench {
    withKey()
    store.keepModels(listOf(OTHER))

    openChooser()

    assertEquals(1, modelsClient.asked.size)
    assertEquals(listOf(ModelChoice(NEW.id, NEW.id), OTHER), choices().choices)
    listed(LIST)
    assertEquals(listOf(NEW, OTHER), choices().choices)
  }

  @Test
  fun `without a key the chooser asks nothing`() = bench {
    openChooser()

    assertTrue(modelsClient.asked.isEmpty())
    assertEquals(null, sentence())
  }

  @Test
  fun `one request at a time`() = bench {
    saveKey()

    openChooser()
    openChooser()

    assertEquals(1, modelsClient.asked.size)
  }

  @Test
  fun `a refused key is told after saving and after opening, and stays saved`() = bench {
    saveKey()
    listed(ModelsAnswer.WrongKey)

    assertEquals(ModelsSentence.WRONG_KEY, sentence())
    assertEquals(MARKER_KEY, keys.read())

    // A later request that does not get through says nothing against it.
    openChooser()
    assertEquals(ModelsSentence.WRONG_KEY, sentence())
    listed(ModelsAnswer.NotSent)
    assertEquals(ModelsSentence.WRONG_KEY, sentence())

    openChooser()
    listed(LIST)
    assertEquals(null, sentence())
  }

  @Test
  fun `a refused key's sentence goes when a key is saved again or removed`() = bench {
    saveKey()
    listed(ModelsAnswer.WrongKey)
    saveKey(NEW_KEY)
    assertEquals(null, sentence())

    listed(ModelsAnswer.WrongKey)
    removeKey()
    assertEquals(null, sentence())
  }

  @Test
  fun `saving a key offline or while the service is busy says nothing`() = bench {
    for (answer in listOf(ModelsAnswer.NotSent, ModelsAnswer.Busy, ModelsAnswer.Failed)) {
      saveKey()
      listed(answer)

      assertEquals("$answer", null, sentence())
    }
  }

  @Test
  fun `an opened chooser with no list says it could not be loaded`() = bench {
    withKey()
    for (answer in listOf(ModelsAnswer.NotSent, ModelsAnswer.Busy, ModelsAnswer.Failed)) {
      openChooser()
      assertEquals("gone when the next request starts", null, sentence())
      listed(answer)

      assertEquals("$answer", ModelsSentence.NOT_LOADED, sentence())
    }

    removeKey()
    assertEquals(null, sentence())
  }

  @Test
  fun `a chooser opened while the request after saving runs is told too`() = bench {
    saveKey()
    openChooser()

    listed(ModelsAnswer.NotSent)

    assertEquals(ModelsSentence.NOT_LOADED, sentence())
  }

  @Test
  fun `with a kept list a failed refresh says nothing`() = bench {
    withKey()
    store.keepModels(listOf(NEW))

    openChooser()
    listed(ModelsAnswer.Failed)

    assertEquals(null, sentence())
    assertEquals(listOf(NEW), choices().choices)
  }

  @Test
  fun `a second save gives up the request made with the first key`() = bench {
    saveKey()
    val first = modelsClient.asked.single()

    saveKey(NEW_KEY)
    first.answer.complete(ModelsAnswer.WrongKey)
    settle()

    assertEquals(listOf(MARKER_KEY, NEW_KEY), modelsClient.asked.map { it.key })
    assertEquals(null, sentence())
  }

  @Test
  fun `remove key clears the list, and an answer on its way changes nothing`() = bench {
    saveKey()
    listed(LIST)
    openChooser()

    // The answer is in, but not yet kept.
    modelsClient.asked.last().answer.complete(ModelsAnswer.Models(listOf(OTHER)))
    removeKey()

    assertTrue(kept().models.isEmpty())
    assertEquals(listOf(ModelChoice(NEW.id, NEW.id)), choices().choices)
  }

  @Test
  fun `delete everything gives the request up and clears the list`() = bench {
    saveKey()
    listed(LIST)
    openChooser()
    modelsClient.asked.last().answer.complete(ModelsAnswer.WrongKey)

    writes.await {
      list.abandon()
      tips.delete()
    }
    settle()

    assertTrue(kept().models.isEmpty())
    assertEquals(null, sentence())
  }

  @Test
  fun `the stored choice is never changed by a list`() = bench {
    withKey()
    settings.update { it.copy(tipsModel = "claude-gone-0") }

    openChooser()
    listed(LIST)

    val shown = choices()
    assertEquals("claude-gone-0", shown.stored)
    assertEquals(false, shown.listed)
    assertEquals("claude-gone-0", settings.settings.first().tipsModel)
  }

  @Test
  fun `a tips file that cannot be read ends nothing, and the chooser is told`() = bench {
    withKey()
    check(File(context.noBackupFilesDir, TIPS_FILE_NAME).mkdirs())

    for (answer in listOf(ModelsAnswer.Failed, LIST)) {
      openChooser()
      listed(answer)

      assertEquals("$answer", ModelsSentence.NOT_LOADED, sentence())
    }
  }

  @Test
  fun `a list shows that the key works, also when it cannot be kept`() = bench {
    withKey()
    store.keepModels(listOf(OTHER))
    openChooser()
    listed(ModelsAnswer.WrongKey)
    // The store writes through this file, so it cannot write any more.
    check(File(context.noBackupFilesDir, "$TIPS_FILE_NAME.tmp/inside").mkdirs())

    openChooser()
    listed(LIST)

    assertEquals(null, sentence())
    assertEquals(listOf(OTHER), kept().models)
  }

  @Test
  fun `a chooser opened between the tap on Save key and the save is told`() = bench {
    withKey()
    list.savingKey()
    openChooser()

    list.keySaved()
    settle()
    listed(ModelsAnswer.NotSent)

    assertEquals(ModelsSentence.NOT_LOADED, sentence())
  }

  @Test
  fun `a client that throws is a failure`() = bench {
    withKey()

    openChooser()
    modelsClient.asked.last().answer.completeExceptionally(IllegalStateException(MARKER_KEY))

    assertEquals(ModelsSentence.NOT_LOADED, sentence())
  }
}
