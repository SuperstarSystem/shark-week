package dev.alinanova.tidalwatch.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import dev.alinanova.tidalwatch.core.backup.MAX_BACKUP_BYTES
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** How much is read or written before looking whether the work was cancelled. */
private const val CHUNK_BYTES = 64 * 1024

/** Opens for writing and empties first: without the "t" a longer old file would leave its end. */
private const val TRUNCATE = "wt"

/** The bytes of a document, as far as they could be had. */
internal sealed interface Bytes {
  class Whole(val bytes: ByteArray) : Bytes

  data object TooBig : Bytes

  data object Unreadable : Bytes
}

/**
 * What [block] gives, or [otherwise] when the provider behind it failed. A provider is another app
 * and may throw anything; its messages may quote names or contents, so they go no further.
 */
internal inline fun <T> asked(otherwise: T, block: () -> T): T =
    try {
      block()
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      otherwise
    }

/** All of [document], if that is no more than [MAX_BACKUP_BYTES]. */
internal suspend fun ContentResolver.bytesOf(document: Uri): Bytes =
    asked(Bytes.Unreadable) {
      // The reported size saves reading a file that is too big. It may be missing or wrong, so
      // reading is bounded too.
      val reported = valueOf(document, DocumentsContract.Document.COLUMN_SIZE)?.toLongOrNull()
      if (reported != null && reported > MAX_BACKUP_BYTES) {
        Bytes.TooBig
      } else {
        openInputStream(document)?.use { it.upToLimit() } ?: Bytes.Unreadable
      }
    }

/**
 * What [document] holds before it is written over. One that cannot be read is known to hold nothing
 * only when the provider says its size is 0: emptying any other could lose what is in it.
 */
internal suspend fun ContentResolver.contentsBefore(document: Uri): Bytes {
  val held = bytesOf(document)
  val empty =
      held == Bytes.Unreadable &&
          asked(null) { valueOf(document, DocumentsContract.Document.COLUMN_SIZE) } == "0"
  return if (empty) Bytes.Whole(ByteArray(0)) else held
}

private suspend fun InputStream.upToLimit(): Bytes {
  val held = ByteArrayOutputStream()
  val chunk = ByteArray(CHUNK_BYTES)
  // One byte past the limit is asked for, to tell a file at the limit from a longer one.
  while (held.size() <= MAX_BACKUP_BYTES) {
    currentCoroutineContext().ensureActive()
    val count = read(chunk, 0, minOf(chunk.size, MAX_BACKUP_BYTES + 1 - held.size()))
    if (count < 0) return Bytes.Whole(held.toByteArray())
    held.write(chunk, 0, count)
  }
  return Bytes.TooBig
}

/** Writes [bytes] as all that [document] holds. True only if closing worked too. */
internal suspend fun ContentResolver.writeWhole(document: Uri, bytes: ByteArray): Boolean =
    asked(false) {
      val stream = openOutputStream(document, TRUNCATE) ?: return false
      stream.use {
        for (from in bytes.indices step CHUNK_BYTES) {
          currentCoroutineContext().ensureActive()
          it.write(bytes, from, minOf(CHUNK_BYTES, bytes.size - from))
        }
        it.flush()
      }
      true
    }

/**
 * Makes [document] as it was [before] a write that did not finish. An empty one is the half file of
 * a new backup and is removed. One whose contents could not be read is left alone.
 */
internal suspend fun ContentResolver.putBack(document: Uri, before: Bytes) {
  if (before !is Bytes.Whole) return
  if (before.bytes.isEmpty()) {
    remove(document)
    return
  }
  // A write that failed before changing anything is not written over: that could only break it.
  val now = bytesOf(document)
  if (now !is Bytes.Whole || !now.bytes.contentEquals(before.bytes)) {
    writeWhole(document, before.bytes)
  }
}

internal fun ContentResolver.remove(document: Uri): Boolean =
    asked(false) { DocumentsContract.deleteDocument(this, document) }

/** One column of what the provider says of [document], or null when it does not say. */
internal fun ContentResolver.valueOf(document: Uri, column: String): String? =
    query(document, arrayOf(column), null, null)?.use { cursor ->
      val index = cursor.getColumnIndex(column)
      if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
