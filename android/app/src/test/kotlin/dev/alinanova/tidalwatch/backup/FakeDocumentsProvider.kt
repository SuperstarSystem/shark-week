package dev.alinanova.tidalwatch.backup

import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private const val AUTHORITY = "dev.alinanova.tidalwatch.test.documents"
private const val ROOT_ID = "root"
private const val OTHER_ID = "other"

/**
 * One folder of a document provider, made to misbehave as real ones may. Every switch starts as a
 * well-behaved provider has it. [install] one for each test.
 */
class FakeDocumentsProvider : DocumentsProvider() {
  private class Entry(var name: String, val file: File, val isFolder: Boolean)

  private val entries = linkedMapOf<String, Entry>()
  private var nextId = 0

  var folderName = "Backups"
  var reportsSize = true
  var reportsNames = true
  var refusesReads = false
  var refusesWrites = false
  var refusesDeletes = false
  var refusesCreates = false

  /** The folder and everything in it is no longer there. */
  var gone = false

  /** Thrown by every call, as a provider with a bug or a withdrawn permission would. */
  var crash: RuntimeException? = null

  /** Said beside the list of the folder, as a provider that could not load it does. */
  var listError: String? = null

  /** The name a new file gets, given the one asked for. */
  var rename: (String) -> String = { it }

  /** Runs when the folder is listed, before the answer: it may block, as a slow provider does. */
  var onList: () -> Unit = {}

  /** Runs when a document has been opened to be written, and emptied. It may block. */
  var onWrite: () -> Unit = {}

  /** How often a document was opened to be read. */
  var reads = 0
    private set

  /** The address of the folder, as the "open folder" screen gives it. */
  val tree: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT_ID)

  /** A second folder, always empty, for choosing another one. */
  val otherTree: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, OTHER_ID)

  val names: List<String>
    get() = entries.values.map { it.name }

  /** Puts a file in the folder, as anyone might; gives its address. */
  fun put(name: String, contents: ByteArray = ByteArray(0)): Uri {
    val id = add(name, isFolder = false)
    entries.getValue(id).file.writeBytes(contents)
    return addressOf(id)
  }

  fun put(name: String, contents: String): Uri = put(name, contents.encodeToByteArray())

  fun putFolder(name: String) {
    add(name, isFolder = true)
  }

  fun exists(document: Uri): Boolean = DocumentsContract.getDocumentId(document) in entries

  fun contentsOf(document: Uri): ByteArray = entry(document).file.readBytes()

  fun textOf(document: Uri): String = contentsOf(document).decodeToString()

  /**
   * The next [times] writes into [document] empty it, take [afterBytes] bytes and then fail.
   * [onFailure] runs just before.
   */
  fun failWrites(document: Uri, afterBytes: Int, times: Int = 1, onFailure: () -> Unit = {}) {
    var left = times
    intercept(document) { file ->
      if (left-- > 0) FailingStream(file, afterBytes, onFailure) else FileOutputStream(file)
    }
  }

  /** Writes into [document] go through, but closing fails: a cloud provider that is offline. */
  fun failCloses(document: Uri, times: Int = 1) {
    var left = times
    intercept(document) { file ->
      if (left-- <= 0) return@intercept FileOutputStream(file)
      object : FileOutputStream(file) {
        override fun close() {
          super.close()
          throw IOException("made-up failure on close")
        }
      }
    }
  }

  private fun intercept(document: Uri, open: (File) -> OutputStream) {
    val file = entry(document).file
    val resolver = checkNotNull(context).contentResolver
    shadowOf(resolver).registerOutputStreamSupplier(document) { open(file) }
  }

  private class FailingStream(
      file: File,
      private var room: Int,
      private val onFailure: () -> Unit,
  ) : OutputStream() {
    private val out = FileOutputStream(file)

    override fun write(byte: Int) = write(byteArrayOf(byte.toByte()), 0, 1)

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
      out.write(bytes, offset, minOf(room, length))
      if (length > room) {
        onFailure()
        throw IOException("made-up failure part way")
      }
      room -= length
    }

    override fun close() = out.close()
  }

  private fun add(name: String, isFolder: Boolean): String {
    val id = "doc-${nextId++}"
    val folder = File(checkNotNull(context).cacheDir, "fake-documents").apply { mkdirs() }
    val file = File(folder, id).apply { writeBytes(ByteArray(0)) }
    entries[id] = Entry(name, file, isFolder)
    return id
  }

  private fun addressOf(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

  private fun entry(document: Uri) = entry(DocumentsContract.getDocumentId(document))

  private fun entry(id: String): Entry {
    check()
    return entries[id] ?: throw FileNotFoundException("made-up: no document")
  }

  private fun check() {
    crash?.let { throw it }
    if (gone) throw FileNotFoundException("made-up: the folder is gone")
  }

  override fun onCreate() = true

  override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf<String>())

  override fun isChildDocument(parentDocumentId: String, documentId: String) =
      parentDocumentId == ROOT_ID

  override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
    val cursor = MatrixCursor(columns(projection))
    if (documentId == ROOT_ID || documentId == OTHER_ID) {
      check()
      val name = folderName.takeIf { reportsNames }
      cursor.addRow(documentId, name, Document.MIME_TYPE_DIR, null)
    } else {
      val entry = entry(documentId)
      cursor.addEntry(documentId, entry)
    }
    return cursor
  }

  override fun queryChildDocuments(
      parentDocumentId: String,
      projection: Array<out String>?,
      sortOrder: String?,
  ): Cursor {
    check()
    onList()
    val cursor = MatrixCursor(columns(projection))
    if (parentDocumentId == ROOT_ID) entries.forEach { (id, entry) -> cursor.addEntry(id, entry) }
    listError?.let {
      cursor.extras = Bundle().apply { putString(DocumentsContract.EXTRA_ERROR, it) }
    }
    return cursor
  }

  override fun openDocument(
      documentId: String,
      mode: String,
      signal: CancellationSignal?,
  ): ParcelFileDescriptor {
    val file = entry(documentId).file
    val writing = 'w' in mode
    if (if (writing) refusesWrites else refusesReads) {
      throw FileNotFoundException("made-up: will not open")
    }
    if (!writing) reads++
    // Robolectric does not truncate by the mode; a real file system does.
    if ('t' in mode) file.writeBytes(ByteArray(0))
    // Opened before the hook, so that a held call truncates nothing when it is let go at last.
    val opened = ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    if (writing) onWrite()
    return opened
  }

  override fun createDocument(
      parentDocumentId: String,
      mimeType: String,
      displayName: String,
  ): String {
    check()
    if (refusesCreates) throw FileNotFoundException("made-up: will not create")
    val asked = rename(displayName)
    // Real providers do not overwrite: they number the second file of a name.
    var name = asked
    var number = 1
    while (name in names) {
      name = "${asked.substringBeforeLast('.')} (${number++}).${asked.substringAfterLast('.')}"
    }
    return add(name, isFolder = false)
  }

  override fun deleteDocument(documentId: String) {
    entry(documentId)
    if (refusesDeletes) throw UnsupportedOperationException("made-up: cannot delete")
    entries.remove(documentId)?.file?.delete()
  }

  private fun columns(projection: Array<out String>?): Array<String> =
      projection?.toList()?.toTypedArray()
          ?: arrayOf(
              Document.COLUMN_DOCUMENT_ID,
              Document.COLUMN_DISPLAY_NAME,
              Document.COLUMN_MIME_TYPE,
              Document.COLUMN_SIZE,
          )

  private fun MatrixCursor.addEntry(id: String, entry: Entry) =
      addRow(
          id,
          entry.name.takeIf { reportsNames },
          if (entry.isFolder) Document.MIME_TYPE_DIR else "application/json",
          entry.file.length().takeIf { reportsSize },
      )

  private fun MatrixCursor.addRow(id: String, name: String?, type: String, size: Long?) {
    val row = newRow()
    val values =
        mapOf(
            Document.COLUMN_DOCUMENT_ID to id,
            Document.COLUMN_DISPLAY_NAME to name,
            Document.COLUMN_MIME_TYPE to type,
            Document.COLUMN_SIZE to size,
        )
    columnNames.forEach { row.add(it, values[it]) }
  }

  companion object {
    /** A new, empty provider that the app's content resolver reaches. */
    fun install(context: Context = RuntimeEnvironment.getApplication()): FakeDocumentsProvider {
      val info =
          ProviderInfo().apply {
            authority = AUTHORITY
            packageName = context.packageName
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
          }
      return Robolectric.buildContentProvider(FakeDocumentsProvider::class.java).create(info).get()
    }
  }
}
