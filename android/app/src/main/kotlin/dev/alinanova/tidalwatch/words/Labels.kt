package dev.alinanova.tidalwatch.words

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R

/*
 * The words shown for what is stored as a key. A built-in symptom or thing has its own resource;
 * anything else is the user's own word and is shown as typed.
 */

/** The label of each key of :core's DEFAULT_SYMPTOMS. */
internal val SYMPTOM_LABELS: Map<String, Int> =
    mapOf(
        "cramps" to R.string.symptom_cramps,
        "bloating" to R.string.symptom_bloating,
        "back pain" to R.string.symptom_back_pain,
        "headache" to R.string.symptom_headache,
        "chest tenderness" to R.string.symptom_chest_tenderness,
        "tiredness" to R.string.symptom_tiredness,
        "low mood" to R.string.symptom_low_mood,
        "irritable" to R.string.symptom_irritable,
        "anxious" to R.string.symptom_anxious,
        "dysphoria" to R.string.symptom_dysphoria,
        "skin breakouts" to R.string.symptom_skin_breakouts,
        "cravings" to R.string.symptom_cravings,
        "nausea" to R.string.symptom_nausea,
        "trouble sleeping" to R.string.symptom_trouble_sleeping,
    )

/** The label of each key of :core's GEAR_SUGGESTIONS. */
internal val GEAR_LABELS: Map<String, Int> =
    mapOf(
        "binder" to R.string.gear_binder,
        "packer" to R.string.gear_packer,
        "STP" to R.string.gear_stp,
        "compression top" to R.string.gear_compression_top,
        "tape" to R.string.gear_tape,
        "pads" to R.string.gear_pads,
        "absorbent underwear" to R.string.gear_absorbent_underwear,
        "cup" to R.string.gear_cup,
        "tampons" to R.string.gear_tampons,
    )

@Composable
fun symptomLabel(key: String): String = SYMPTOM_LABELS[key]?.let { stringResource(it) } ?: key

fun symptomLabel(context: Context, key: String): String =
    SYMPTOM_LABELS[key]?.let(context::getString) ?: key

@Composable fun gearLabel(key: String): String = GEAR_LABELS[key]?.let { stringResource(it) } ?: key

fun gearLabel(context: Context, key: String): String =
    GEAR_LABELS[key]?.let(context::getString) ?: key

/** The key of the built-in symptom that [typed] names in the language of now, or null. */
fun builtInSymptom(context: Context, typed: String): String? =
    builtIn(SYMPTOM_LABELS, context, typed)

/** The key of the built-in thing that [typed] names in the language of now, or null. */
fun builtInGear(context: Context, typed: String): String? = builtIn(GEAR_LABELS, context, typed)

/** A key as it is, or else a label in either case. The comparison does not go by the locale. */
private fun builtIn(labels: Map<String, Int>, context: Context, typed: String): String? {
  val word = typed.trim()
  return word.takeIf { it in labels }
      ?: labels.entries
          .firstOrNull { context.getString(it.value).equals(word, ignoreCase = true) }
          ?.key
}
