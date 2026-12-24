package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TEXT = 4.5
private const val LINE = 3.0

private val SURFACES =
    listOf(
        "background",
        "surface",
        "surfaceDim",
        "surfaceBright",
        "surfaceContainerLowest",
        "surfaceContainerLow",
        "surfaceContainer",
        "surfaceContainerHigh",
        "surfaceContainerHighest",
        "surfaceVariant",
    )

private val OWN_PAIRS =
    listOf(
        "onPrimary" to "primary",
        "onPrimaryContainer" to "primaryContainer",
        "onSecondary" to "secondary",
        "onSecondaryContainer" to "secondaryContainer",
        "onTertiary" to "tertiary",
        "onTertiaryContainer" to "tertiaryContainer",
        "onBackground" to "background",
        "onError" to "error",
        "onErrorContainer" to "errorContainer",
        "inverseOnSurface" to "inverseSurface",
        "inversePrimary" to "inverseSurface",
    ) +
        listOf("Primary", "Secondary", "Tertiary").flatMap { name ->
          val fixed = name.lowercase() + "Fixed"
          listOf("on${name}Fixed", "on${name}FixedVariant").flatMap { on ->
            listOf(on to fixed, on to fixed + "Dim")
          }
        }

/**
 * Each pair of roles used for text, as front to back. "primary" to "surfaceContainer" is the
 * selected tab's label on the navigation bar (see [tidalNavigationBarItemColors]). "errorContainer"
 * is left out for "primary": the error colours are Material's baseline, not the theme's.
 */
private val TEXT_PAIRS =
    (OWN_PAIRS +
            SURFACES.flatMap { listOf("onSurface" to it, "onSurfaceVariant" to it) } +
            (SURFACES + listOf("primaryContainer", "secondaryContainer", "tertiaryContainer")).map {
              "primary" to it
            })
        .distinct()

/** A pair that is below its minimum, with the ratio it has, to two places. */
private data class Short(
    val theme: ThemeName,
    val dark: Boolean,
    val front: String,
    val back: String,
    val ratio: Double,
)

class ContrastTest {
  @Test
  fun every_pair_reaches_its_minimum() {
    val failing = mutableListOf<String>()
    for (short in NAMED_THEMES.flatMap { shortPairs(it, false) + shortPairs(it, true) }) {
      failing += short.toString()
    }
    assertEquals("Below the minimum", emptyList<String>(), failing)
  }

  @Test
  fun every_flow_shade_can_be_read() {
    for (level in FlowLevel.entries - FlowLevel.NONE) {
      val shade = checkNotNull(FixedFlowColors[level])
      val ratio = ratio(shade.content, shade.container)
      assertTrue("$level: $ratio", ratio >= TEXT)
    }
  }

  /** The shark fact is on the page's own colour, so that the tide does not run through it. */
  @Test
  fun the_shark_fact_can_be_read_on_its_backing() {
    for (theme in NAMED_THEMES) {
      for (dark in listOf(false, true)) {
        val colors = colorSchemeFor(theme, dark)
        val ratio = ratio(colors.onSurfaceVariant, colors.background)
        assertTrue("$theme, dark $dark: $ratio", ratio >= TEXT)
      }
    }
  }

  /** The pairs of one set that are below their minimum, their ratios to two places. */
  private fun shortPairs(theme: ThemeName, dark: Boolean): List<Short> {
    val colors = colorSchemeFor(theme, dark).colors()
    val pairs = TEXT_PAIRS.map { it to TEXT } + (("outline" to "surface") to LINE)
    return pairs.mapNotNull { (pair, minimum) ->
      val (front, back) = pair
      val ratio = ratio(colors.getValue(front), colors.getValue(back))
      if (ratio < minimum) Short(theme, dark, front, back, rounded(ratio)) else null
    }
  }

  private fun rounded(ratio: Double) = "%.2f".format(Locale.ROOT, ratio).toDouble()

  /** WCAG's contrast ratio. */
  private fun ratio(first: Color, second: Color): Double {
    val (low, high) = listOf(first.luminance(), second.luminance()).sorted()
    return (high + 0.05) / (low + 0.05)
  }

  private fun ColorScheme.colors(): Map<String, Color> =
      roles().mapValues { Color(0xff000000 or it.value.drop(1).toLong(radix = 16)) }
}
