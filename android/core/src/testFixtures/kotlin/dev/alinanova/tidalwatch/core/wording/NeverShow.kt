package dev.alinanova.tidalwatch.core.wording

import java.text.Normalizer

/** The language of the plain values folder. Its list is applied to every language. */
const val ENGLISH = "en"

/**
 * One language's never-show words. With [wholeWords] a word counts only when it stands alone;
 * without, anywhere inside a longer one too, for a language that joins words or writes no spaces.
 */
class NeverShowList(val words: List<String>, val wholeWords: Boolean = true)

private val ENGLISH_WORDS: List<String> =
    listOf(
        // The usual word
        "period",
        "periods",
        "period's",
        // Other words for it
        "menstrual",
        "menstrually",
        "menstruate",
        "menstruates",
        "menstruated",
        "menstruating",
        "menstruation",
        "menstruations",
        "menses",
        "time of the month",
        "pms",
        // Fertility
        "fertility",
        "fertile",
        "fertile window",
        "ovulation",
        "ovulate",
        "ovulates",
        "ovulated",
        "ovulating",
        "infertile",
        "infertility",
        "conceive",
        "conceives",
        "conceived",
        "conceiving",
        "conception",
        "conceptions",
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
        "feminine",
        "girl",
        "girls",
        "lady",
        "ladies",
        // Anatomy
        "uterus",
        "uteruses",
        "vagina",
        "vaginas",
        "breast",
        "breasts",
        "womb",
        "wombs",
        "cervix",
        "cervixes",
        "cervices",
        "cervical",
        "ovary",
        "ovaries",
        "ovarian",
        "uterine",
        "vaginal",
        "vulva",
        "vulvas",
        "vulvae",
        "anatomy",
        "anatomies",
        "anatomical",
        "anatomically",
        // Guilt (HANDOFF.md section 2, point 5)
        "streak",
        "streaks",
        "missed a day",
        "missed days",
        "you forgot",
    )

/**
 * The words the app never shows (HANDOFF.md section 2), for each language it has words in, by the
 * language's code ("pl", also for a values-pl-rPL folder). Every form is written out: no rule adds
 * endings. Which words belong here is a product decision. A new values folder of a language needs
 * its list here (TRANSLATING.md).
 */
val NEVER_SHOW: Map<String, NeverShowList> = mapOf(ENGLISH to NeverShowList(ENGLISH_WORDS))

/**
 * The English words of [NEVER_SHOW] that the tips instructions name on purpose, to forbid them,
 * spelled as they are there. TIPS_SYSTEM holds these and no other listed word.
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
        "anatomical",
    )

// Curly and prime marks, the modifier apostrophe, the acute and grave accents, the fullwidth mark.
private val QUOTE_LOOK_ALIKES =
    Regex("[\\x{2018}\\x{2019}\\x{201B}\\x{2032}\\x{02BC}\\x{00B4}\\x{0060}\\x{FF07}]")
// The soft hyphen, the zero-width non-joiner and joiner, the word joiner and the byte order mark:
// invisible, so a word with one inside still reads as the word.
private val INVISIBLES = Regex("[\\x{00AD}\\x{200C}\\x{200D}\\x{2060}\\x{FEFF}]")
// The zero-width space is both: it is invisible inside a word, and it is what separates words in
// Thai, Khmer and Lao. So the text is looked at twice, with it dropped and with it as a space.
private val ZERO_WIDTH_SPACE = Regex("\\x{200B}")
private val COMBINING_MARKS = Regex("\\p{M}+")
private val SPACE_RUNS = Regex("[\\s\\p{Z}]+")

private fun pattern(word: String, wholeWords: Boolean): Regex {
  val exact = Regex.escape(fold(word, ""))
  return Regex(if (wholeWords) "(?<![\\p{L}\\p{N}])$exact(?![\\p{L}\\p{N}])" else exact)
}

/**
 * The words of [language]'s list in [lists] found in [text], in the list's order, each once; empty
 * when it is clean. The language must have a list.
 *
 * Words count in any letter case, after folding accents and look-alike quote marks and dropping
 * invisible characters (soft hyphen, zero-width ones). A zero-width space counts both ways, as
 * nothing and as a space, so that a word split by one is found as one word and as two. Where only
 * whole words count, a word ends at anything that is not a letter or a digit. A phrase matches
 * across any run of spaces or line breaks. Escapes written out in a source file are not decoded
 * here: whoever reads the file does that first.
 */
fun neverShowHits(
    text: String,
    language: String = ENGLISH,
    lists: Map<String, NeverShowList> = NEVER_SHOW,
): List<String> {
  val list = lists.getValue(language)
  val foldings = listOf(fold(text, ""), fold(text, " "))
  return list.words.filter { word ->
    val pattern = pattern(word, list.wholeWords)
    foldings.any { pattern.containsMatchIn(it) }
  }
}

// Quote marks come first: decomposing turns an acute accent standing alone into a space.
private fun fold(text: String, zeroWidthSpace: String): String =
    Normalizer.normalize(
            text
                .replace(INVISIBLES, "")
                .replace(ZERO_WIDTH_SPACE, zeroWidthSpace)
                .replace(QUOTE_LOOK_ALIKES, "'"),
            Normalizer.Form.NFKD,
        )
        .replace(COMBINING_MARKS, "")
        .lowercase()
        .replace(SPACE_RUNS, " ")
