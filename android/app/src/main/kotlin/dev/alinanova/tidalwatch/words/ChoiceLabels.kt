package dev.alinanova.tidalwatch.words

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName

/* The words shown for the choices that are enums in :core: flow, theme and check-in mode. */

@Composable fun flowLabel(level: FlowLevel): String = stringResource(flowWords(level))

fun flowLabel(context: Context, level: FlowLevel): String = context.getString(flowWords(level))

@Composable fun themeLabel(name: ThemeName): String = stringResource(themeWords(name))

fun themeLabel(context: Context, name: ThemeName): String = context.getString(themeWords(name))

@Composable fun checkinLabel(mode: CheckinMode): String = stringResource(checkinWords(mode))

fun checkinLabel(context: Context, mode: CheckinMode): String =
    context.getString(checkinWords(mode))

@StringRes
private fun flowWords(level: FlowLevel) =
    when (level) {
      FlowLevel.NONE -> R.string.flow_none
      FlowLevel.SPOTTING -> R.string.flow_spotting
      FlowLevel.LIGHT -> R.string.flow_light
      FlowLevel.MEDIUM -> R.string.flow_medium
      FlowLevel.HEAVY -> R.string.flow_heavy
    }

@StringRes
private fun themeWords(name: ThemeName) =
    when (name) {
      ThemeName.CLASSIC -> R.string.theme_classic
      ThemeName.OCEAN -> R.string.theme_ocean
      ThemeName.PURPLE -> R.string.theme_purple
      ThemeName.KELP -> R.string.theme_kelp
      ThemeName.TRANS -> R.string.theme_trans
      ThemeName.NONBINARY -> R.string.theme_nonbinary
      ThemeName.AGENDER -> R.string.theme_agender
      ThemeName.WALLPAPER -> R.string.theme_wallpaper
    }

@StringRes
private fun checkinWords(mode: CheckinMode) =
    when (mode) {
      CheckinMode.OFF -> R.string.check_ins_choice_off
      CheckinMode.SHARK -> R.string.check_ins_choice_shark_week
      CheckinMode.MORE -> R.string.check_ins_choice_more
    }
