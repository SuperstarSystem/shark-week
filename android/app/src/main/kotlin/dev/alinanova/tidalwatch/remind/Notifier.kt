package dev.alinanova.tidalwatch.remind

import dev.alinanova.tidalwatch.core.lists.Message

/**
 * The one thing that touches Android's notifications, so that what decides on a reminder can be
 * tested without them.
 */
interface Notifier {
  /** Whether a notification of this [kind] would reach the user: allowed, and not switched off. */
  fun canShow(kind: Part): Boolean

  /**
   * Shows [message] in place of the one of its [kind] that is up. False when it could not be handed
   * to Android: a reminder that did not show must not be recorded as shown.
   */
  fun show(kind: Part, message: Message): Boolean

  /** Takes away everything shown, for "Delete everything". */
  fun clearAll()
}
