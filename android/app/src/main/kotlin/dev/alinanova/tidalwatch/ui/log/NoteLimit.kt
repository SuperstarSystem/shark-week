package dev.alinanova.tidalwatch.ui.log

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.maxTextLength
import dev.alinanova.tidalwatch.core.model.MAX_NOTE_LENGTH
import dev.alinanova.tidalwatch.core.model.cutPoint

/**
 * The field stops at the longest note: of what is typed or pasted only what fits goes in, and the
 * cursor ends after it. A note that was longer already, stored before there was a limit, is cut at
 * its end by the first change to it, so that the field never shows more than is saved.
 */
internal object NoteLimit : InputTransformation {
  override fun SemanticsPropertyReceiver.applySemantics() {
    maxTextLength = MAX_NOTE_LENGTH
  }

  override fun TextFieldBuffer.transformInput() {
    val excess = length - MAX_NOTE_LENGTH
    // A move of the cursor comes this way too, and changes nothing.
    if (excess <= 0 || changes.changeCount == 0) return
    if (originalText.length > MAX_NOTE_LENGTH) {
      replace(cutPoint(asCharSequence(), MAX_NOTE_LENGTH), length, "")
      return
    }
    val put = changes.getRange(changes.changeCount - 1)
    val from = cutPoint(asCharSequence(), put.max - excess)
    // Nothing of what was put in fits: the field stays as it was, cursor and all.
    if (from <= put.min) revertAllChanges() else replace(from, put.max, "")
  }
}
