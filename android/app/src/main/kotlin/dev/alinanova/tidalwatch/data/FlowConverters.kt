package dev.alinanova.tidalwatch.data

import androidx.room3.ColumnTypeConverter
import dev.alinanova.tidalwatch.core.model.FlowLevel

/** Flow is stored as [FlowLevel.key], null when it was not logged. */
internal class FlowConverters {
  @ColumnTypeConverter fun toText(flow: FlowLevel?): String? = flow?.key

  /** The stored text is the user's, so it is not part of the message. */
  @ColumnTypeConverter
  fun toFlow(text: String?): FlowLevel? = text?.let {
    checkNotNull(FlowLevel.fromKey(it)) { "A stored flow level is not known" }
  }
}
