package dev.alinanova.tidalwatch.words

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import dev.alinanova.tidalwatch.R

/** The daily shark facts, in the app's language. `factOfDay` of :core says which is today's. */
class SharkFacts(private val facts: Array<String>) {
  constructor(context: Context) : this(context.resources.getStringArray(R.array.shark_facts))

  val count: Int
    get() = facts.size

  fun at(index: Int): String = facts[index]
}

@Composable fun sharkFacts(): SharkFacts = SharkFacts(stringArrayResource(R.array.shark_facts))
