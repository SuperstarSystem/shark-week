package dev.alinanova.tidalwatch.tips

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

internal const val TIPS_FILE_NAME = "tips.json"

/**
 * What the tips file holds: the [tips] of [date], the day that tips on opening last ran, and the
 * list of [models] last fetched for the key, empty when there is none. [rewrite] is not in the
 * file. The store writes only a value that differs from the one it has, and a damaged file reads as
 * empty, so clearing counts it up to write over bytes that may hold tips.
 */
internal data class KeptTips(
    val date: LocalDate? = null,
    val tips: String = "",
    val openedOn: LocalDate? = null,
    val models: List<ModelChoice> = emptyList(),
    val rewrite: Int = 0,
) {
  /** The tips of [day], or empty: they are shown only on their own date. */
  fun tipsOn(day: LocalDate): String = if (date == day) tips else ""

  /** Says nothing of the tips. */
  override fun toString() = "KeptTips"
}

/** A day just marked as the day tips on opening ran, and the mark that was there [before]. */
internal data class OpeningMark(val day: LocalDate, val before: LocalDate?)

/**
 * Today's tips, the day of the last automatic request and the list of models, in a small file in
 * the no-backup folder, which Android leaves out of backups and device transfers. The file is
 * opened when it is first used, and is in use until [scope] has ended. A change is on the disk when
 * its function returns.
 */
internal class TipsStore(context: Context, scope: CoroutineScope) {
  private val app = context.applicationContext
  private val store =
      DataStoreFactory.create(serializer = TipsSerializer, scope = scope) {
        File(app.noBackupFilesDir, TIPS_FILE_NAME)
      }

  /** Set from a [clearTips] that has not worked, so that what was to go is not used meanwhile. */
  private val hidden = MutableStateFlow(false)

  /** The same for the list of models, from a [clearModels] that has not worked. */
  private val hiddenModels = MutableStateFlow(false)

  val kept: Flow<KeptTips> =
      combine(store.data, hidden, hiddenModels) { kept, hideTips, hideModels ->
        val shown = if (hideTips) kept.copy(date = null, tips = "") else kept
        if (hideModels) shown.copy(models = emptyList()) else shown
      }

  /** Keeps [text] as the tips of [date], in place of any others. */
  suspend fun keep(date: LocalDate, text: String) {
    store.updateData { it.copy(date = date, tips = text) }
    hidden.value = false
  }

  /** Keeps [models] in place of the list before. */
  suspend fun keepModels(models: List<ModelChoice>) {
    store.updateData { it.copy(models = models) }
    hiddenModels.value = false
  }

  /**
   * Removes the list of models. The tips and the day of the last automatic request stay. If the
   * file cannot be written this throws, and [kept] has no list until a later write of one works.
   */
  suspend fun clearModels() {
    hiddenModels.value = true
    store.updateData { it.copy(models = emptyList(), rewrite = it.rewrite + 1) }
    hiddenModels.value = false
  }

  /**
   * Removes the tips. The day of the last automatic request and the list of models stay. If the
   * file cannot be written this throws, and [kept] has no tips until a later write of them works.
   */
  suspend fun clearTips() {
    hidden.value = true
    store.updateData { it.copy(date = null, tips = "", rewrite = it.rewrite + 1) }
    hidden.value = false
  }

  /** Marks [day] in one step, or gives null when it is marked already. */
  suspend fun markOpened(day: LocalDate): OpeningMark? {
    var mark: OpeningMark? = null
    store.updateData {
      mark = if (it.openedOn == day) null else OpeningMark(day, it.openedOn)
      it.copy(openedOn = day)
    }
    return mark
  }

  /** Puts back what was there before [mark]. */
  suspend fun unmarkOpened(mark: OpeningMark) {
    store.updateData { if (it.openedOn == mark.day) it.copy(openedOn = mark.before) else it }
  }

  /** Removes everything, for "Delete everything". */
  suspend fun clear() {
    store.updateData { KeptTips(rewrite = it.rewrite + 1) }
  }

  override fun toString() = "TipsStore"
}
