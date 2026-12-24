package dev.alinanova.tidalwatch.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.Failure
import dev.alinanova.tidalwatch.ui.common.FinSplash
import dev.alinanova.tidalwatch.ui.common.TideBackground
import dev.alinanova.tidalwatch.ui.theme.FlagStripe
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import dev.alinanova.tidalwatch.ui.theme.tidalNavigationBarItemColors

/**
 * What is around every screen: the top bar, the bottom bar and the theme. [content] draws the
 * screen of the selected tab, with the tide behind it and a fin past it each time [splashes] goes
 * up. While [look] is null only a plain background is drawn, in the phone's light or dark colour.
 */
@Composable
fun AppShell(
    look: ShellLook?,
    tab: Tab,
    onTab: (Tab) -> Unit,
    splashes: Int,
    modifier: Modifier = Modifier,
    notice: ShellNotice? = null,
    content: @Composable (Tab) -> Unit,
) {
  if (look == null) {
    // The window's own background (themes.xml), so that the start does not change colour.
    val background =
        if (isSystemInDarkTheme()) android.R.color.system_background_dark
        else android.R.color.system_background_light
    Box(modifier.fillMaxSize().background(colorResource(background))) {
      // With nothing to show, a failed read is why, and still has to be said.
      if (notice != null) {
        Said(notice, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
      }
    }
    return
  }
  // Back goes home from another tab. On Home the system has it, with its back preview.
  BackHandler(enabled = tab != Tab.HOME) { onTab(Tab.HOME) }
  TidalTheme(look.theme) {
    Scaffold(
        modifier = modifier,
        topBar = { TopBar(look.theme) },
        bottomBar = { BottomBar(tab, onTab) },
        // The bars take care of the top and the bottom.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    ) { padding ->
      // The keyboard covers the bottom bar; only what it covers above the bar moves the screen.
      // The padding is read when the content is laid out, not copied into plain values while it
      // is composed: the bars' heights follow the window's insets, which arrive after the first
      // composition, and a copy would lag one frame behind them, with the content under the bar.
      val between = Modifier.padding(remember(padding) { Between(padding) })
      val beside = Modifier.padding(remember(padding) { Beside(padding) })
      Box(Modifier.fillMaxSize().then(between).consumeWindowInsets(padding)) {
        // The tide and the fin take the whole width; only the content stays clear of the sides.
        TideBackground(look.tideLevel, look.tide, Modifier.align(Alignment.BottomCenter))
        Box(Modifier.fillMaxSize().then(beside).imePadding()) { content(tab) }
        FinSplash(splashes, Modifier.align(AbsoluteAlignment.BottomLeft).padding(bottom = 8.dp))
        // Here and not in the Scaffold's own place for it: this one stays above the keyboard.
        Said(notice, Modifier.align(Alignment.BottomCenter).then(beside).imePadding())
      }
    }
  }
}

/** The Scaffold's padding above and below, each read when asked for, at layout. */
private class Between(private val padding: PaddingValues) : PaddingValues {
  override fun calculateTopPadding() = padding.calculateTopPadding()

  override fun calculateBottomPadding() = padding.calculateBottomPadding()

  override fun calculateLeftPadding(layoutDirection: LayoutDirection) = 0.dp

  override fun calculateRightPadding(layoutDirection: LayoutDirection) = 0.dp
}

/** The Scaffold's padding at the start and end, each read when asked for, at layout. */
private class Beside(private val padding: PaddingValues) : PaddingValues {
  override fun calculateTopPadding() = 0.dp

  override fun calculateBottomPadding() = 0.dp

  override fun calculateLeftPadding(layoutDirection: LayoutDirection) =
      padding.calculateLeftPadding(layoutDirection)

  override fun calculateRightPadding(layoutDirection: LayoutDirection) =
      padding.calculateRightPadding(layoutDirection)
}

/**
 * The failure that waits, in a snackbar. A sheet or a dialog is a window over this one, which would
 * hide it: it is said once this window is the one in front again.
 */
@Composable
private fun Said(notice: ShellNotice?, modifier: Modifier = Modifier) {
  val host = remember { SnackbarHostState() }
  val inFront = LocalWindowInfo.current.isWindowFocused
  val failure = notice?.failure
  val sentence = failure?.let { stringResource(it.sentence) }
  LaunchedEffect(failure, inFront) {
    if (failure != null && sentence != null && inFront) {
      host.showSnackbar(sentence, duration = SnackbarDuration.Long)
      notice.said(failure)
    }
  }
  SnackbarHost(host, modifier)
}

private val Failure.sentence: Int
  get() =
      when (this) {
        Failure.SAVE -> R.string.save_failed
        Failure.READ -> R.string.read_failed
        Failure.SETTINGS_READ -> R.string.settings_read_failed
      }

@Composable
private fun TopBar(theme: ThemeName) {
  val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
  // The whole width also with no stripe: a narrower bar is put at the left, whatever the language.
  Column(Modifier.fillMaxWidth().windowInsetsPadding(insets)) {
    Row(
        Modifier.padding(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      FinMark(theme)
      Text(
          stringResource(R.string.app_name),
          Modifier.semantics { heading() },
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
      )
    }
    FlagStripe(theme, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 4.dp))
  }
}

/**
 * The labels go when one of them would not fit on its line with a little room at its sides, as with
 * the largest font: the icons then stay alone, and carry the names for screen readers.
 */
@Composable
private fun BottomBar(selected: Tab, onTab: (Tab) -> Unit) {
  val labels = Tab.entries.associateWith { stringResource(it.label) }
  val measurer = rememberTextMeasurer()
  val style = MaterialTheme.typography.labelMedium
  BoxWithConstraints {
    // The bar leaves 8dp between its items, and none at the screen's edges: a label keeps 4dp clear
    // on each side.
    val room = (maxWidth - 8.dp * (Tab.entries.size - 1)) / Tab.entries.size - 8.dp
    val widest = labels.values.maxOf { measurer.measure(it, style, softWrap = false).size.width }
    val fit = with(LocalDensity.current) { widest <= room.toPx() }
    NavigationBar {
      for ((tab, name) in labels) {
        NavigationBarItem(
            selected = tab == selected,
            onClick = { onTab(tab) },
            icon = {
              Icon(painterResource(tab.icon), contentDescription = name.takeUnless { fit })
            },
            label = if (fit) ({ Text(name) }) else null,
            colors = tidalNavigationBarItemColors(),
        )
      }
    }
  }
}

private val Tab.label: Int
  get() =
      when (this) {
        Tab.HOME -> R.string.tab_home
        Tab.LOG -> R.string.tab_log
        Tab.HISTORY -> R.string.tab_history
        Tab.SETTINGS -> R.string.tab_settings
      }

private val Tab.icon: Int
  get() =
      when (this) {
        Tab.HOME -> R.drawable.ic_tab_home
        Tab.LOG -> R.drawable.ic_tab_log
        Tab.HISTORY -> R.drawable.ic_calendar
        Tab.SETTINGS -> R.drawable.ic_tab_settings
      }
