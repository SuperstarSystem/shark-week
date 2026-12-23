package dev.alinanova.tidalwatch.ui.theme

import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every light set but Classic's comes out of Material's tonal algorithm again, unchanged. */
class GeneratedLightSchemesTest {
  @Test fun ocean() = check(ThemeName.OCEAN, accent = 0xff4cc3ff)

  @Test fun purple() = check(ThemeName.PURPLE, accent = 0xffc4a8ff)

  @Test fun kelp() = check(ThemeName.KELP, accent = 0xff6fe0b8)

  @Test fun trans() = check(ThemeName.TRANS, accent = 0xff5bcefa, flag = 0xfff5a9b8)

  @Test fun nonbinary() = check(ThemeName.NONBINARY, accent = 0xfffcf434, flag = 0xff9c59d1)

  @Test fun agender() = check(ThemeName.AGENDER, accent = 0xffb8f483)

  /** `flag` is the second seed, which gives the four tertiary roles. */
  private fun check(theme: ThemeName, accent: Long, flag: Long? = null) {
    val expected = tonalSpot(accent).roles().toMutableMap()
    if (flag != null) {
      val second = tonalSpot(flag).roles()
      expected["tertiary"] = second.getValue("primary")
      expected["onTertiary"] = second.getValue("onPrimary")
      expected["tertiaryContainer"] = second.getValue("primaryContainer")
      expected["onTertiaryContainer"] = second.getValue("onPrimaryContainer")
    }
    assertEquals(expected.toSortedMap(), colorSchemeFor(theme, dark = false).roles().toSortedMap())
  }

  private fun tonalSpot(seed: Long): DynamicScheme =
      SchemeTonalSpot(
          sourceColorHct = Hct.fromInt(seed.toInt()),
          isDark = false,
          contrastLevel = 0.0,
          specVersion = ColorSpec.SpecVersion.SPEC_2021,
          platform = DynamicScheme.Platform.PHONE,
      )

  private fun DynamicScheme.roles(): Map<String, String> =
      mapOf(
              "primary" to primary,
              "onPrimary" to onPrimary,
              "primaryContainer" to primaryContainer,
              "onPrimaryContainer" to onPrimaryContainer,
              "inversePrimary" to inversePrimary,
              "secondary" to secondary,
              "onSecondary" to onSecondary,
              "secondaryContainer" to secondaryContainer,
              "onSecondaryContainer" to onSecondaryContainer,
              "tertiary" to tertiary,
              "onTertiary" to onTertiary,
              "tertiaryContainer" to tertiaryContainer,
              "onTertiaryContainer" to onTertiaryContainer,
              "background" to background,
              "onBackground" to onBackground,
              "surface" to surface,
              "onSurface" to onSurface,
              "surfaceVariant" to surfaceVariant,
              "onSurfaceVariant" to onSurfaceVariant,
              "surfaceTint" to surfaceTint,
              "inverseSurface" to inverseSurface,
              "inverseOnSurface" to inverseOnSurface,
              "error" to error,
              "onError" to onError,
              "errorContainer" to errorContainer,
              "onErrorContainer" to onErrorContainer,
              "outline" to outline,
              "outlineVariant" to outlineVariant,
              "scrim" to scrim,
              "surfaceBright" to surfaceBright,
              "surfaceDim" to surfaceDim,
              "surfaceContainer" to surfaceContainer,
              "surfaceContainerHigh" to surfaceContainerHigh,
              "surfaceContainerHighest" to surfaceContainerHighest,
              "surfaceContainerLow" to surfaceContainerLow,
              "surfaceContainerLowest" to surfaceContainerLowest,
              "primaryFixed" to primaryFixed,
              "primaryFixedDim" to primaryFixedDim,
              "onPrimaryFixed" to onPrimaryFixed,
              "onPrimaryFixedVariant" to onPrimaryFixedVariant,
              "secondaryFixed" to secondaryFixed,
              "secondaryFixedDim" to secondaryFixedDim,
              "onSecondaryFixed" to onSecondaryFixed,
              "onSecondaryFixedVariant" to onSecondaryFixedVariant,
              "tertiaryFixed" to tertiaryFixed,
              "tertiaryFixedDim" to tertiaryFixedDim,
              "onTertiaryFixed" to onTertiaryFixed,
              "onTertiaryFixedVariant" to onTertiaryFixedVariant,
          )
          .mapValues { "#%06x".format(it.value and 0xffffff) }
}
