package dev.alinanova.tidalwatch.ui.log

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import java.time.LocalDate

/** What rounding can put a line that is all in sight over an edge by. */
private const val ROUNDING = 0.5f

/**
 * Watches whether the line under the note can be seen: all of it inside the part of the screen that
 * scrolls, which the keyboard makes shorter. [report] gets the line's day when that starts, and
 * null when it stops.
 *
 * Both ends are watched: scrolling moves the line, and the keyboard only resizes the scrolling
 * part, with the line staying where it was.
 */
internal class NoteLine(private val report: (LocalDate?) -> Unit) {
  private var area: LayoutCoordinates? = null
  private var line: LayoutCoordinates? = null
  private var day: LocalDate? = null
  private var reported: LocalDate? = null

  /** For the part that scrolls, ahead of the scrolling itself. */
  val areaModifier = Modifier.onGloballyPositioned {
    area = it
    look()
  }

  /** For the line under the note. */
  val lineModifier = Modifier.onGloballyPositioned {
    line = it
    look()
  }

  fun about(day: LocalDate?) {
    this.day = day
    look()
  }

  private fun look() {
    val now = day?.takeIf { inSight() }
    if (now == reported) return
    reported = now
    report(now)
  }

  private fun inSight(): Boolean {
    val area = area?.takeIf { it.isAttached }
    val line = line?.takeIf { it.isAttached }
    if (area == null || line == null) return false
    val box = area.localBoundingBoxOf(line, clipBounds = false)
    return box.height > 0 && box.top >= -ROUNDING && box.bottom <= area.size.height + ROUNDING
  }
}
