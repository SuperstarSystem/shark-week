package dev.alinanova.tidalwatch.ui.home

import android.content.Context
import dev.alinanova.tidalwatch.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The words of the two tips cards, against index.html: `renderHome`, `renderSettings` with its HTML
 * entities decoded, `requestTips` and `maybeAutoTips`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class TipsStringsTest {
  private val words: Context = RuntimeEnvironment.getApplication()

  private fun check(expected: List<Pair<Int, String>>) =
      assertEquals(expected.map { it.second }, expected.map { words.getString(it.first) })

  @Test
  fun `the Tips card`() =
      check(
          listOf(
              R.string.tips_title to "Tips",
              R.string.tips_include_notes to "Include my notes",
              R.string.tips_get to "Get tips",
              R.string.tips_more to "More tips",
              R.string.tips_thinking to "Thinking...",
          )
      )

  @Test
  fun `the sentences under the tips`() =
      check(
          listOf(
              R.string.tips_wrong_key to "That key is not working. Check it in Settings.",
              R.string.tips_busy to "Claude is busy right now. Try again in a little while.",
              R.string.tips_went_wrong to "Something went wrong. Try again later.",
              R.string.tips_none to "Couldn't get tips this time.",
              R.string.tips_not_reached to
                  "Could not reach Claude. Check your connection and try again.",
              R.string.tips_opening_failed to
                  "Today's tips could not be fetched. You can tap Get tips to try again.",
              R.string.tips_waiting to "Today's tips will wait until you are online.",
              // Not in the web app, which names its three models and never lists them.
              R.string.tips_no_such_model to
                  "That model is no longer available. Pick another in Settings.",
          )
      )

  @Test
  fun `the card on Settings`() =
      check(
          listOf(
              R.string.settings_tips_title to "Tips from Claude (optional)",
              R.string.settings_tips_about to
                  "Off unless you enter a key. Each time you tap Get tips, a short summary of " +
                      "your recent logs is sent to Anthropic. It costs roughly 1–3 US cents per " +
                      "ask on the best model, about 1 cent on the middle one, and much less on " +
                      "the cheapest. Nothing is sent automatically unless you turn on \"Get tips " +
                      "when I open the app\" below. Your key is stored only on this phone.",
              R.string.settings_key_label to "Anthropic API key",
              R.string.settings_key_hint to "Paste key here",
              R.string.settings_key_saved_hint to "Key saved (hidden)",
              R.string.settings_key_save to "Save key",
              R.string.settings_key_remove to "Remove key",
              R.string.settings_tips_on_open to "Get tips when I open the app (once a day)",
              R.string.settings_tips_on_open_about to
                  "This sends a short summary to Anthropic once a day, the first time you open " +
                      "the app. About 1–3 cents a day on the best model. Today's tips are kept " +
                      "on this phone so opening the app again does not ask again.",
              R.string.settings_model to "Model",
              R.string.settings_model_best to "Best (Claude Opus 5.5)",
              R.string.settings_model_middle to "Middle (Claude Sonnet 5.5)",
              R.string.settings_model_cheapest to "Cheapest (Claude Haiku 5.5)",
          )
      )
}
