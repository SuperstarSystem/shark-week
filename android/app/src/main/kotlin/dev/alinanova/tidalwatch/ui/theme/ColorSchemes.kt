package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import dev.alinanova.tidalwatch.core.model.ThemeName

// The dark sets and Classic light are the web app's colours, from the top of index.html. Two of
// Classic light's are a little darker than the web app's, so that every pair reaches 4.5 to 1:
// muted was #5b6f7f and accent was #1f7f86.

private val ClassicLightWeb =
    WebColors(
        bg = Color(0xffeef2f5),
        card = Color(0xffffffff),
        ink = Color(0xff14293a),
        muted = Color(0xff586b7b),
        line = Color(0xffd3dde4),
        accent = Color(0xff1c747b),
        accentInk = Color(0xffffffff),
        soft = Color(0xffdcecee),
        warn = Color(0xfffff3d6),
        warnInk = Color(0xff5a4300),
        // The dark look's preview colour is too pale on white.
        onSecondary = Color(0xffffffff),
    )

private val ClassicDarkWeb =
    WebColors(
        bg = Color(0xff0c1a29),
        card = Color(0xff142a3f),
        ink = Color(0xffe6eef3),
        muted = Color(0xff94a8b6),
        line = Color(0xff25415a),
        accent = Color(0xff3fb0b4),
        accentInk = Color(0xff06222a),
        soft = Color(0xff1b3b50),
        warn = Color(0xff3a3217),
        warnInk = Color(0xfff2deaa),
        // The fourth preview colour of THEMES.
        secondary = Color(0xff6f93ab),
    )

private val OceanDarkWeb =
    WebColors(
        bg = Color(0xff08182e),
        card = Color(0xff0f2a4a),
        ink = Color(0xffe8f1fb),
        muted = Color(0xff9bb4cf),
        line = Color(0xff1e4270),
        accent = Color(0xff4cc3ff),
        accentInk = Color(0xff04203a),
        soft = Color(0xff14365c),
        warn = Color(0xff1a3a5e),
        warnInk = Color(0xffcfe6ff),
    )

private val PurpleDarkWeb =
    WebColors(
        bg = Color(0xff170f2b),
        card = Color(0xff241a42),
        ink = Color(0xffefe9fb),
        muted = Color(0xffb3a6d3),
        line = Color(0xff3b2d66),
        accent = Color(0xffc4a8ff),
        accentInk = Color(0xff1d0f3d),
        soft = Color(0xff31245a),
        warn = Color(0xff3a2a63),
        warnInk = Color(0xffe8dcff),
    )

private val KelpDarkWeb =
    WebColors(
        bg = Color(0xff07201c),
        card = Color(0xff0e332c),
        ink = Color(0xffe5f5ef),
        muted = Color(0xff93bcb0),
        line = Color(0xff1d5246),
        accent = Color(0xff6fe0b8),
        accentInk = Color(0xff03241b),
        soft = Color(0xff15463b),
        warn = Color(0xff1f4a3c),
        warnInk = Color(0xffd6f5e6),
    )

private val TransDarkWeb =
    WebColors(
        bg = Color(0xff0d1b2e),
        card = Color(0xff15273f),
        ink = Color(0xffeef6fb),
        muted = Color(0xffa3b8c9),
        line = Color(0xff2b4766),
        accent = Color(0xff5bcefa),
        accentInk = Color(0xff04202e),
        soft = Color(0xff1c3556),
        warn = Color(0xff3b2431),
        warnInk = Color(0xfff5a9b8),
    )

private val NonbinaryDarkWeb =
    WebColors(
        bg = Color(0xff121212),
        card = Color(0xff1f1f1f),
        ink = Color(0xfff4f4f4),
        muted = Color(0xffb5b5b5),
        line = Color(0xff3a3a3a),
        accent = Color(0xfffcf434),
        accentInk = Color(0xff2c2c2c),
        soft = Color(0xff2b2b2b),
        warn = Color(0xff2d2142),
        warnInk = Color(0xffdcc2f5),
    )

private val AgenderDarkWeb =
    WebColors(
        bg = Color(0xff0f0f0f),
        card = Color(0xff1c1c1c),
        ink = Color(0xfff2f2f2),
        muted = Color(0xffb0b0b0),
        line = Color(0xff383838),
        accent = Color(0xffb8f483),
        accentInk = Color(0xff12220a),
        soft = Color(0xff262626),
        warn = Color(0xff26301f),
        warnInk = Color(0xffd4f5b0),
    )

private val ClassicLight =
    webColorScheme(ClassicLightWeb, ClassicDarkWeb.asOpposite, lightColorScheme())

private val ClassicDark =
    webColorScheme(ClassicDarkWeb, ClassicLightWeb.asOpposite, darkColorScheme())

private val OceanDark = webColorScheme(OceanDarkWeb, OceanLight.asOpposite, darkColorScheme())

private val PurpleDark = webColorScheme(PurpleDarkWeb, PurpleLight.asOpposite, darkColorScheme())

private val KelpDark = webColorScheme(KelpDarkWeb, KelpLight.asOpposite, darkColorScheme())

private val TransDark = webColorScheme(TransDarkWeb, TransLight.asOpposite, darkColorScheme())

private val NonbinaryDark =
    webColorScheme(NonbinaryDarkWeb, NonbinaryLight.asOpposite, darkColorScheme())

private val AgenderDark = webColorScheme(AgenderDarkWeb, AgenderLight.asOpposite, darkColorScheme())

private class Sets(val light: ColorScheme, val dark: ColorScheme)

/**
 * The colour set of a named theme. Not for [ThemeName.WALLPAPER], whose colours come from the
 * phone: they need a Context.
 */
fun colorSchemeFor(theme: ThemeName, dark: Boolean): ColorScheme {
  val sets =
      when (theme) {
        ThemeName.CLASSIC -> Sets(ClassicLight, ClassicDark)
        ThemeName.OCEAN -> Sets(OceanLight, OceanDark)
        ThemeName.PURPLE -> Sets(PurpleLight, PurpleDark)
        ThemeName.KELP -> Sets(KelpLight, KelpDark)
        ThemeName.TRANS -> Sets(TransLight, TransDark)
        ThemeName.NONBINARY -> Sets(NonbinaryLight, NonbinaryDark)
        ThemeName.AGENDER -> Sets(AgenderLight, AgenderDark)
        ThemeName.WALLPAPER -> throw IllegalArgumentException("Wallpaper colours need a Context")
      }
  return if (dark) sets.dark else sets.light
}
