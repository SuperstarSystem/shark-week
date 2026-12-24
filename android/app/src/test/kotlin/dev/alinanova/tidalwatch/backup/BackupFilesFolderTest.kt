package dev.alinanova.tidalwatch.backup

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BackupFilesFolderTest {
  private val files = BackupFiles(RuntimeEnvironment.getApplication(), Dispatchers.Unconfined)
  private lateinit var provider: FakeDocumentsProvider

  @Before
  fun install() {
    provider = FakeDocumentsProvider.install()
  }

  private fun list() = runBlocking { files.list(provider.tree) }

  private fun create(name: String) = runBlocking { files.create(provider.tree, name) }

  private fun delete(document: Uri) = runBlocking { files.delete(document) }

  @Test
  fun listsTheFilesOfTheFolderWithoutItsFolders() {
    val mine = provider.put("mine.json")
    val stranger = provider.put("holiday.jpg")
    provider.putFolder("older")

    assertEquals(
        listOf(FolderDocument(mine, "mine.json"), FolderDocument(stranger, "holiday.jpg")),
        list(),
    )
  }

  @Test
  fun aFolderThatCannotBeListedIsNotAnEmptyOne() {
    assertEquals(emptyList<FolderDocument>(), list())

    provider.listError = "made-up: offline"
    assertNull(list())
    provider.listError = null

    provider.crash = SecurityException()
    assertNull(list())
    provider.crash = null

    provider.gone = true
    assertNull(list())
    assertNull(runBlocking { files.list(Uri.parse("content://no.such.provider/nothing")) })
  }

  @Test
  fun createsAFileAndSaysWhichNameItGot() {
    val first = checkNotNull(create("backup.json"))
    val second = checkNotNull(create("backup.json"))

    assertEquals("backup.json", first.name)
    assertEquals("backup (1).json", second.name)
    assertEquals(listOf("backup.json", "backup (1).json"), provider.names)
    assertTrue(runBlocking { files.write(first.document, "text") })
    assertEquals("text", provider.textOf(first.document))
  }

  @Test
  fun aFileThatCannotBeCreatedOrNamedIsNoFile() {
    provider.refusesCreates = true
    assertNull(create("backup.json"))
    provider.refusesCreates = false

    provider.reportsNames = false
    assertNull(create("backup.json"))
    assertEquals(emptyList<String>(), provider.names)

    provider.gone = true
    assertNull(create("backup.json"))
  }

  @Test
  fun saysWhetherAFileWasDeleted() {
    val document = provider.put("old.json")

    provider.refusesDeletes = true
    assertFalse(delete(document))
    assertTrue(provider.exists(document))

    provider.refusesDeletes = false
    assertTrue(delete(document))
    assertFalse(provider.exists(document))
    assertFalse(delete(document))
  }

  @Test
  fun tellsTheNameOfTheFolder() {
    provider.folderName = "Tide backups"
    assertEquals("Tide backups", runBlocking { files.folderName(provider.tree) })

    provider.gone = true
    assertNull(runBlocking { files.folderName(provider.tree) })
  }

  @Test
  fun keepsAndReleasesThePermissionForAFolder() = runBlocking {
    assertFalse(files.isKept(provider.tree))

    assertTrue(files.keep(provider.tree))
    assertTrue(files.isKept(provider.tree))

    assertTrue(files.release(provider.tree))
    assertFalse(files.isKept(provider.tree))
  }
}
