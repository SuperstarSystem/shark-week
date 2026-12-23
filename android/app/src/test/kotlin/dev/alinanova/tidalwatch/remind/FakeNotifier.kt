package dev.alinanova.tidalwatch.remind

import dev.alinanova.tidalwatch.core.lists.Message

/** A [Notifier] that keeps what it was given to show. */
class FakeNotifier : Notifier {
  /** The kinds that may show; take one out as if its permission or channel were off. */
  val allowed = Part.entries.toMutableSet()

  /** The kinds whose [show] fails. */
  val failing = mutableSetOf<Part>()

  /** Everything shown, oldest first. */
  val shown = mutableListOf<Pair<Part, Message>>()

  override fun canShow(kind: Part) = kind in allowed

  override fun show(kind: Part, message: Message): Boolean {
    check(kind !in failing) { "Could not show" }
    if (kind !in allowed) return false
    shown += kind to message
    return true
  }

  override fun clearAll() = shown.clear()
}
