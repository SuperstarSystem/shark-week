package dev.alinanova.tidalwatch.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.theme.TidalCard

/** A sentence that stands until "OK". [shown] says whether there is anything to say. */
@Composable
internal fun NoticeCard(shown: Boolean, @StringRes sentence: Int, onOk: () -> Unit) {
  // Always there, so that a screen reader says what appears in it.
  Column(
      Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
      }
  ) {
    if (!shown) return@Column
    TidalCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
      Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(sentence))
        Button(onOk, Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT)) {
          Text(stringResource(R.string.button_ok))
        }
      }
    }
  }
}
