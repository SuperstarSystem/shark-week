package dev.alinanova.tidalwatch.ui.log

import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.model.FlowLevel
import java.time.LocalDate

/** Made-up days for the screen's tests and pictures. */
internal val LOG_TODAY: LocalDate = LocalDate.parse("2024-03-20")

internal object LogStates {
  val empty =
      LogState(
          day = LOG_TODAY,
          today = LOG_TODAY,
          flow = null,
          symptoms = DEFAULT_SYMPTOMS,
          selected = emptySet(),
          note = "",
          question = null,
      )

  val typical =
      empty.copy(
          flow = FlowLevel.MEDIUM,
          selected = setOf("cramps", "tiredness"),
          note = "Slept in and had some tea.",
      )

  val unkept = typical.copy(noteUnkept = true)

  private val own =
      listOf(
          "sore knees",
          "cold feet",
          "wanting salty things and then sweet one",
          "a heavy feeling in both legs all evening",
          "itchy skin",
          "dizzy on the stairs",
          "very vivid and strange dreams at night",
          "thirsty",
          "hiccups",
      )

  val busy =
      typical.copy(
          day = LOG_TODAY.minusDays(3),
          flow = FlowLevel.HEAVY,
          symptoms = DEFAULT_SYMPTOMS + own,
          selected = setOf("cramps", "headache", "sore knees", own[2], own[3]),
          note =
              "Woke up early and went back to bed for a while.\n" +
                  "A warm bath helped more than anything else did.\n\n" +
                  "Walked to the shop in the afternoon, slowly, and rested after. " +
                  "Soup for dinner, and an early night with a book about the sea.\n" +
                  "Remember to buy more tea.",
      )
}
