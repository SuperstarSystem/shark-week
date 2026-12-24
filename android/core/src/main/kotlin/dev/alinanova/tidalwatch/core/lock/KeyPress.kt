package dev.alinanova.tidalwatch.core.lock

/** A key of the number pad. */
sealed interface PadKey

/** What a key of the pad does. */
sealed interface KeyPress {
  data object Ignored : KeyPress

  /** The digits are now [entry]. */
  data class Typed(val entry: PinEntry) : KeyPress

  /** OK under [PIN_MIN] digits. The digits stay. */
  data object TooShort : KeyPress

  /** OK with a PIN that can be checked. */
  data class Check(val entry: PinEntry) : KeyPress
}

/** While a wait runs or a check is under way, the pad takes nothing. */
fun keyPress(entry: PinEntry, key: PadKey, waiting: Boolean, busy: Boolean): KeyPress =
    when {
      waiting || busy -> KeyPress.Ignored
      key is LockEvent.Digit -> KeyPress.Typed(entry.digit(key.digit))
      key == LockEvent.Delete -> KeyPress.Typed(entry.deleted())
      entry.longEnough -> KeyPress.Check(entry)
      else -> KeyPress.TooShort
    }
