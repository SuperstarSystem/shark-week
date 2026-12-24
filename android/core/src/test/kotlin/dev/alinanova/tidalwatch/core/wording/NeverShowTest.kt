package dev.alinanova.tidalwatch.core.wording

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val WORDS = NEVER_SHOW.getValue(ENGLISH).words

class NeverShowTest {
  /**
   * The agreed words, so that one cannot drop out of the list, or join it, unseen: those of the
   * wording guard plan, and those the maintainer added with ALI-6775.
   */
  private val table =
      listOf(
          "period, periods, period's",
          "menstrual, menstrually, menstruate, menstruates, menstruated, menstruating, menstruation",
          "menstruations, menses, time of the month, pms",
          "fertility, fertile, fertile window, ovulation, ovulate, ovulates, ovulated, ovulating",
          "infertile, infertility, conceive, conceives, conceived, conceiving, conception",
          "conceptions",
          "pregnancy, pregnancies, pregnant",
          "female, females, woman, women, woman's, women's, women's health",
          "feminine, girl, girls, lady, ladies",
          "uterus, uteruses, vagina, vaginas, breast, breasts",
          "womb, wombs, cervix, cervixes, cervices, cervical, ovary, ovaries, ovarian, uterine",
          "vaginal, vulva, vulvas, vulvae, anatomy, anatomies, anatomical, anatomically",
          "streak, streaks, missed a day, missed days, you forgot",
      )

  /** Characters that look like an apostrophe. */
  private val marks =
      listOf(0x2018, 0x2019, 0x201B, 0x2032, 0x02BC, 0x00B4, 0x0060, 0xFF07).map { Char(it) }

  private val eAcute = Char(0x00E9)
  private val aGrave = Char(0x00E0)
  private val combiningAcute = Char(0x0301)
  private val combiningDiaeresis = Char(0x0308)

  @Test
  fun theListIsTheOneInThePlan() {
    assertEquals(table.flatMap { it.split(", ") }, WORDS)
  }

  @Test
  fun theWordsForTheTipsInstructionsAreTheOnesInThePlan() {
    val expected =
        "fertility, ovulation, pregnancy, women, female, uterus, vagina, breasts, anatomical"
    assertEquals(expected.split(", "), NEVER_SHOW_IN_TIPS_SYSTEM)
    assertTrue(WORDS.containsAll(NEVER_SHOW_IN_TIPS_SYSTEM))
  }

  @Test fun findsEachWordAlone() = assertEachWordFound { it }

  @Test
  fun findsEachWordCapitalised() = assertEachWordFound { word ->
    word.replaceFirstChar { it.uppercase() }
  }

  @Test fun findsEachWordInUpperCase() = assertEachWordFound { it.uppercase() }

  @Test
  fun findsEachWordWithPunctuationAroundIt() {
    val around =
        listOf(
            "(" to ")",
            "\"" to "\".",
            "'" to "'",
            "${Char(0x2018)}" to "${Char(0x2019)}",
            "Your " to ", soon!",
            "a-" to "-b",
            "key_" to "_key",
            "${Char(0x2026)}" to "?",
        )
    for ((before, after) in around) {
      assertEachWordFound { "$before$it$after" }
    }
  }

  @Test
  fun findsAWordWrittenWithALookAlikeApostrophe() {
    val withApostrophe = WORDS.filter { '\'' in it }
    assertTrue(withApostrophe.isNotEmpty())
    for (word in withApostrophe) {
      for (mark in marks) {
        assertFound(word, word.replace('\'', mark))
      }
    }
  }

  @Test
  fun findsAWordWrittenWithAccents() {
    // An accent as part of the letter, and as a mark after it.
    assertEachWordFound { it.replace('e', eAcute).replace('a', aGrave) }
    assertEachWordFound {
      it.replace("e", "e$combiningAcute").replace("o", "o$combiningDiaeresis")
    }
  }

  @Test
  fun findsAWordWithAnInvisibleCharacterInsideIt() {
    // A soft hyphen, and the zero-width space, non-joiner, joiner, word joiner and byte order mark.
    val invisible = listOf(0x00AD, 0x200B, 0x200C, 0x200D, 0x2060, 0xFEFF).map { Char(it) }
    for (mark in invisible) {
      assertEachWordFound { it.substring(0, 2) + mark + it.substring(2) }
      assertEachWordFound { it.replace(" ", "$mark $mark") }
    }
  }

  @Test
  fun findsAWordSeparatedByAZeroWidthSpaceFromTheOnesAroundIt() {
    // In Thai, Khmer and Lao it is what separates words, so a whole word still stands alone.
    val space = Char(0x200B)
    assertEachWordFound { "x$space$it" }
    assertEachWordFound { "$it${space}x" }
    assertEachWordFound { "x$space$it${space}x" }
  }

  @Test
  fun findsAPhraseSplitOverSpacesAndLineBreaks() {
    val phrases = WORDS.filter { ' ' in it }
    assertTrue(phrases.isNotEmpty())
    val noBreakSpace = "${Char(0x00A0)}"
    val lineSeparator = "${Char(0x2028)}"
    for (phrase in phrases) {
      for (gap in listOf("\n", "\r\n", "  ", "\t", " \n    ", noBreakSpace, lineSeparator)) {
        assertFound(phrase, phrase.replace(" ", gap))
      }
    }
  }

  @Test
  fun findsSeveralWordsInTheListsOrderAndEachOnce() {
    val first = WORDS.first()
    val last = WORDS.last()
    assertEquals(listOf(first, last), neverShowHits("$last, $first, $last"))
  }

  @Test
  fun ignoresLongerWordsThatContainAListedOne() {
    for (text in listOf("periodic", "Periodically", "womanly", "femaleness", "breaststroke")) {
      assertEquals(emptyList<String>(), neverShowHits(text), text)
    }
    for (word in WORDS) {
      for (text in listOf("x$word", "${word}x", "2$word", "${word}2", "$eAcute$word")) {
        // A phrase or a form with an apostrophe still holds its shorter words whole.
        assertTrue(word !in neverShowHits(text), text)
      }
    }
  }

  @Test
  fun findsTheAddedWordsInASentence() {
    val sentences =
        mapOf(
            "That time of the month again." to "time of the month",
            "Menstrual cramps are common." to "menstrual",
            "Trying to conceive?" to "conceive",
            "A girl's guide" to "girl",
            "Ladies, take note." to "ladies",
            "Feeling PMS-y?" to "pms",
            "A 3-day streak!" to "streak",
            "You missed a day." to "missed a day",
            "Looks like you forgot to log." to "you forgot",
        )
    for ((text, word) in sentences) {
      assertEquals(listOf(word), neverShowHits(text), text)
    }
  }

  @Test
  fun ignoresWordsThatOnlyLookLikeTheAddedOnes() {
    // "cycle" on its own is an ordinary word, and stays off the list.
    val clean =
        listOf(
            "Your cycle so far",
            "A bicycle ride",
            "A common misconception",
            "A preconceived idea",
            "Your girlfriend, a ladybird and a wombat",
            "A streaky sky",
            "Forgot your PIN?",
            "Thank you. Forgot something?",
            "It is 9 PM.",
            "Missed it? A daytime nap helps.",
        )
    for (text in clean) {
      assertEquals(emptyList<String>(), neverShowHits(text), text)
    }
  }

  @Test
  fun findsNothingInCleanText() {
    assertEquals(emptyList<String>(), neverShowHits(""))
    assertEquals(emptyList<String>(), neverShowHits(" \n "))
    assertEquals(emptyList<String>(), neverShowHits("Shark week: your chest may feel sore."))
  }

  @Test
  fun aListFindsItsWordsAloneOrAnywhereAsItSays() {
    val lists =
        mapOf(
            "xx" to NeverShowList(listOf("zorblat", "vum pix")),
            "yy" to NeverShowList(listOf("zorblat", "vum pix"), wholeWords = false),
        )
    val joined = "a Zorblats and vum\npixes"
    assertEquals(emptyList<String>(), neverShowHits(joined, "xx", lists))
    assertEquals(listOf("zorblat", "vum pix"), neverShowHits(joined, "yy", lists))
    assertEquals(listOf("zorblat"), neverShowHits("(zorblat)", "xx", lists))
    val accented = mapOf("xx" to NeverShowList(listOf("Zörblat")))
    for (text in listOf("zorblat", "zo${combiningDiaeresis}rblat")) {
      assertEquals(listOf("Zörblat"), neverShowHits(text, "xx", accented), text)
    }
  }

  private fun assertEachWordFound(write: (String) -> String) {
    for (word in WORDS) {
      assertFound(word, write(word))
    }
  }

  private fun assertFound(word: String, text: String) {
    assertTrue(word in neverShowHits(text), "not found in: $text")
  }
}
