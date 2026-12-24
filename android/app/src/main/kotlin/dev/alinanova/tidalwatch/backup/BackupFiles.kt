package dev.alinanova.tidalwatch.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val JSON_TYPE = "application/json"

private const val READ_AND_WRITE =
    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/** What reading a document gave. */
internal sealed interface DocumentRead {
  class Text(val text: String) : DocumentRead

  data object TooBig : DocumentRead

  data object Unreadable : DocumentRead
}

/**
 * Marks work whose caller stopped waiting for it, as a provider did not answer. When the provider
 * does, that work must not tidy up: the run that took its place may be using the same files.
 */
internal class GivenUp : AbstractCoroutineContextElement(Key) {
  @Volatile var yes = false

  companion object Key : CoroutineContext.Key<GivenUp>
}

internal suspend fun givenUp(): Boolean = coroutineContext[GivenUp]?.yes == true

/** A document in a folder, under the name the provider has for it. */
internal data class FolderDocument(val document: Uri, val name: String)

/**
 * The files the user picked, on the phone or with a cloud provider. This package is the only one
 * that talks to document providers. They differ and can fail at any step, so nothing here throws
 * for a provider's failure and nothing is taken to have worked unless the provider did it.
 */
internal class BackupFiles(context: Context, private val io: CoroutineContext) {
  private val resolver: ContentResolver = context.applicationContext.contentResolver

  /** The text of [document], read as UTF-8, if it is no larger than a backup may be. */
  suspend fun read(document: Uri): DocumentRead =
      withContext(io) {
        when (val read = resolver.bytesOf(document)) {
          is Bytes.Whole -> DocumentRead.Text(read.bytes.decodeToString())
          Bytes.TooBig -> DocumentRead.TooBig
          Bytes.Unreadable -> DocumentRead.Unreadable
        }
      }

  /**
   * Makes [text] all that [document] holds; true when that was saved. The document may be a file
   * the user chose to replace, so when the save fails or is cancelled it is left as it was, as far
   * as the provider allows. One whose contents cannot be kept, as it is too large or cannot be
   * read, is not touched.
   */
  suspend fun write(document: Uri, text: String): Boolean {
    var before: Bytes? = null
    return try {
      withContext(io) {
        val bytes = text.encodeToByteArray()
        val old = resolver.contentsBefore(document).also { before = it }
        if (old !is Bytes.Whole) return@withContext false
        resolver.writeWhole(document, bytes).also { saved ->
          if (!saved) resolver.putBack(document, old)
        }
      }
    } catch (cancelled: CancellationException) {
      if (!givenUp()) {
        before?.let { withContext(NonCancellable + io) { resolver.putBack(document, it) } }
      }
      throw cancelled
    }
  }

  /** The files directly in [tree], or null when the folder could not be listed. */
  suspend fun list(tree: Uri): List<FolderDocument>? =
      withContext(io) { asked(null) { resolver.filesIn(tree) } }

  /**
   * A new empty JSON file in [tree], or null. The provider may give it another name than [name], so
   * the answer says which it got. A call that is cancelled leaves no file.
   */
  suspend fun create(tree: Uri, name: String): FolderDocument? {
    var made: Uri? = null
    return try {
      withContext(io) {
        asked(null) {
          made = DocumentsContract.createDocument(resolver, folderOf(tree), JSON_TYPE, name)
          made?.let { document ->
            val given = resolver.nameOf(document)
            if (given == null) resolver.remove(document)
            given?.let { FolderDocument(document, it) }
          }
        }
      }
    } catch (cancelled: CancellationException) {
      if (!givenUp()) made?.let { withContext(NonCancellable + io) { resolver.remove(it) } }
      throw cancelled
    }
  }

  /** True when the provider removed [document]; some cannot. */
  suspend fun delete(document: Uri): Boolean = withContext(io) { resolver.remove(document) }

  /** What the provider calls the folder [tree], or null. */
  suspend fun folderName(tree: Uri): String? =
      withContext(io) { asked(null) { resolver.nameOf(folderOf(tree)) } }

  /** Keeps the permission for [tree] over restarts; true when it is held. */
  suspend fun keep(tree: Uri): Boolean =
      withContext(io) {
        asked(false) {
          resolver.takePersistableUriPermission(tree, READ_AND_WRITE)
          resolver.holds(tree)
        }
      }

  /** Gives the permission for [tree] back; false when there was none to give. */
  suspend fun release(tree: Uri): Boolean =
      withContext(io) {
        asked(false) {
          resolver.releasePersistableUriPermission(tree, READ_AND_WRITE)
          true
        }
      }

  /** Gives back every permission the app has kept, for "Delete everything". */
  suspend fun releaseAll() {
    withContext(io) {
      asked(Unit) {
        resolver.persistedUriPermissions.forEach {
          asked(Unit) { resolver.releasePersistableUriPermission(it.uri, READ_AND_WRITE) }
        }
      }
    }
  }

  /**
   * Whether the permission for [tree] is still held. The folder itself may be gone all the same.
   */
  suspend fun isKept(tree: Uri): Boolean = withContext(io) { asked(false) { resolver.holds(tree) } }
}

private fun folderOf(tree: Uri): Uri =
    DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

private fun ContentResolver.nameOf(document: Uri): String? =
    asked(null) { valueOf(document, DocumentsContract.Document.COLUMN_DISPLAY_NAME) }

private fun ContentResolver.holds(tree: Uri): Boolean = persistedUriPermissions.any {
  it.uri == tree && it.isReadPermission && it.isWritePermission
}

/** Folders in the folder are left out: a backup is never one. */
private fun ContentResolver.filesIn(tree: Uri): List<FolderDocument>? {
  val children =
      DocumentsContract.buildChildDocumentsUriUsingTree(
          tree,
          DocumentsContract.getTreeDocumentId(tree),
      )
  val columns =
      arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
      )
  return query(children, columns, null, null)?.use { cursor ->
    // A provider that could not load the folder says so here, beside whatever rows it has.
    if (cursor.extras.getString(DocumentsContract.EXTRA_ERROR) != null) return null
    val (id, name, type) = columns.map(cursor::getColumnIndexOrThrow)
    buildList {
      while (cursor.moveToNext()) {
        val documentId = cursor.getString(id)
        val displayName = cursor.getString(name)
        val isFolder = cursor.getString(type) == DocumentsContract.Document.MIME_TYPE_DIR
        if (documentId != null && displayName != null && !isFolder) {
          val document = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
          add(FolderDocument(document, displayName))
        }
      }
    }
  }
}
