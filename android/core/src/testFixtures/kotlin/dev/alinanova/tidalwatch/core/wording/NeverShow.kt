package dev.alinanova.tidalwatch.core.wording

import java.text.Normalizer

/**
 * The words the app never shows (HANDOFF.md section 2), with every form written out: no rule adds
 * endings. Which words belong here is a product decision.
 */
val NEVER_SHOW: List<String> =
    listOf(
        // The usual word
        "period",
        "periods",
        "period's",
        // Fertility
        "fertility",
        "fertile",
        "fertile window",
        "ovulation",
        "ovulate",
        "ovulates",
        "ovulated",
        "ovulating",
        // Pregnancy
        "pregnancy",
        "pregnancies",
        "pregnant",
        // Gendered
        "female",
        "females",
        "woman",
        "women",
        "woman's",
        "women's",
        "women's health",
        // Anatomy
        "uterus",
        "uteruses",
        "vagina",
        "vaginas",
        "breast",
        "breasts",
    )

/**
 * The words of [NEVER_SHOW] that the tips instructions name on purpose, to forbid them, spelled as
 * they are there. TIPS_SYSTEM holds these and no other listed word.
 */
val NEVER_SHOW_IN_TIPS_SYSTEM: List<String> =
    listOf(
        "fertility",
        "ovulation",
        "pregnancy",
        "women",
        "female",
        "uterus",
        "vagina",
        "breasts",
    )

// Curly and prime marks, the modifier apostrophe, the acute and grave accents, the fullwidth mark.
private val QUOTE_LOOK_ALIKES =
    Regex("[\\x{2018}\\x{2019}\\x{201B}\\x{2032}\\x{02BC}\\x{00B4}\\x{0060}\\x{FF07}]")
private val COMBINING_MARKS = Regex("\\p{M}+")
private val SPACE_RUNS = Regex("[\\s\\p{Z}]+")

private val PATTERNS: List<Pair<String, Regex>> = NEVER_SHOW.map { word ->
  word to Regex("(?<![\\p{L}\\p{N}])${Regex.escape(word)}(?![\\p{L}\\p{N}])")
}

/**
 * The words of [NEVER_SHOW] found in [text], in the list's order, each once; empty when it is
 * clean.
 *
 * Only whole words count, in any letter case, after folding accents and look-alike quote marks. A
 * word ends at anything that is not a letter or a digit, and a phrase matches across any run of
 * spaces or line breaks. Escapes written out in a source file are not decoded here: whoever reads
 * the file does that first.
 */
fun neverShowHits(text: String): List<String> {
  val folded = fold(text)
  return PATTERNS.filter { (_, pattern) -> pattern.containsMatchIn(folded) }.map { it.first }
}

// Quote marks come first: decomposing turns an acute accent standing alone into a space.
private fun fold(text: String): String =
    Normalizer.normalize(text.replace(QUOTE_LOOK_ALIKES, "'"), Normalizer.Form.NFKD)
        .replace(COMBINING_MARKS, "")
        .lowercase()
        .replace(SPACE_RUNS, " ")
