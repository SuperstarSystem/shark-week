package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.KeyPress
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockSheet
import dev.alinanova.tidalwatch.core.lock.PadKey
import dev.alinanova.tidalwatch.core.lock.PinEntry
import dev.alinanova.tidalwatch.core.lock.keyPress

/** The two entries of a new PIN. */
internal class NewPinEntry {
  private var typed = PinEntry()
  private var first: PinEntry? = null
  private var says: LockSentence? = null

  /** The new PIN once it has been typed twice the same, else null. */
  fun press(key: PadKey, busy: Boolean): PinEntry? {
    var same: PinEntry? = null
    when (val press = keyPress(typed, key, waiting = false, busy = busy)) {
      KeyPress.Ignored -> Unit
      is KeyPress.Typed -> {
        typed = press.entry
        says = null
      }
      KeyPress.TooShort -> says = LockSentence.TooShort
      is KeyPress.Check -> same = entered(press.entry)
    }
    return same
  }

  /** Back to the first entry. */
  fun clear() {
    typed = PinEntry()
    first = null
    says = null
  }

  /** Drops the digits of the entry under way, but keeps the first one. */
  fun dropTyped() {
    typed = PinEntry()
  }

  fun sheet(busy: Boolean) = LockSheet.NewPin(first != null, typed.size, busy, says)

  private fun entered(entry: PinEntry): PinEntry? {
    val before = first
    typed = PinEntry()
    says = null
    return when {
      before == null -> {
        first = entry
        null
      }
      before.read() == entry.read() -> entry
      else -> {
        first = null
        says = LockSentence.NewPinsDiffer
        null
      }
    }
  }
}
