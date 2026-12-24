# Adding a language

No Kotlin has to change, apart from the list of words in step 4 and, for a few languages, the tests in
step 5. The examples are for German (`de`).
All paths are under `android/`.

## Steps

1. Make `app/src/main/res/values-de/` and copy into it `strings.xml`, `arrays.xml` and
   `donottranslate.xml` from `app/src/main/res/values/`.
2. In `donottranslate.xml`, set `words_language` to the folder's language: `de`. The app counts by
   this language's plural rules, and asks Claude to answer in it.
3. Translate `strings.xml` and `arrays.xml`. The comment above each entry says where it shows, what
   fills its places and how long it may be. Delete the entries marked `translatable="false"`.
4. Add the language's never-show words to `NEVER_SHOW` in
   `core/src/testFixtures/kotlin/dev/alinanova/tidalwatch/core/wording/NeverShow.kt`, under `"de"`.
   Write out every form, for every topic of the English list (other words for the usual word,
   fertility, pregnancy, gendered words, anatomy, guilt). Where the language joins words or writes no spaces, set
   `wholeWords = false`, so that a word is also found inside another. The English list is applied as
   well. Nothing is scanned without a list: the build fails.
5. Some tests use a real language as one the app does not ship: `fr`, `ja`, `ar`, `fa` and `pl`, and
   `de` in one. If yours is among them, first point those tests to another language that is not
   shipped, one that still shows what the test is about (its plural forms or its digits). All are
   under `app/src/test/`, in `kotlin/dev/alinanova/tidalwatch/` unless said:
   - `fr`, `ja`, `ar`, `pl`: `ui/common/PluralsTest.kt`.
   - `ja`: `ui/history/HistoryStringsTest.kt`, `ui/home/HomeStringsTest.kt`, `di/AppContainerTest.kt`.
   - `ar`: `ui/common/LocaleDigitsTest.kt`. `fa`: `ui/home/HomeScreenTest.kt`.
   - `ar`, `fa`: `words/WordsDirectionTest.kt`, and for `ar` `DirectionActivityTest.kt`. These need
     another right to left language, such as `ur`.
   - `pl`: `words/OtherLanguage.kt`, `words/OtherLanguageTest.kt`, `di/AppContainerTest.kt` ("Polish")
     and `resources/other-language/strings.xml`. `uk` picks the same plural forms for the counts
     tested.
   - `de`: `ui/history/HistoryScreenTest.kt`.
6. Run `mise run check`.
7. Look at every screen on an emulator or a phone, with the app set to the language in Android's
   settings for the app. Turn on a reminder.
8. **Have a person who speaks the language read it all**, in the app. The checks cannot tell whether
   the words are kind, right or natural.

The build writes the language into Android's per-app language list by itself.

## Rules the words must keep

They come from section 2 of `HANDOFF.md`. Changing one needs the maintainer's say-so.

- **"shark week" is the name.** Translate it as a playful name of the same kind. Never use the usual
  word for it, or a medical one.
- **Never show:** fertility, ovulation, "fertile window", pregnancy, anatomy, "female" or "women's
  health", articles or content tabs. Nothing that assumes the reader's gender or body. This covers
  any word you would add by habit, and any form the language gives a gender: choose a neutral one.
- **A guess stays a guess.** Keep every "might", "may", "about" and "guess".
- **No guilt and no streaks.** A missed day is never a failure, and nobody is pushed to log.
- **Calm and gentle.** Messages show on a lock screen: say no more than the English does.

## Rules of the files

- Keep `%1$s`, `%1$d` and the like as they are. They may move within the sentence. A plural form may leave
  the number out ("one day"), but may not add or retype a place. `PlaceholdersTest` compares them with
  the English in every string and plural form, and rejects a format such as `%y`; Lint does not
  look inside `<plurals>`.
- Give every plural each form your language needs, such as `few` and `many`.
- Arrays keep their order and length. A fact is chosen by the date, and each message title goes with
  the body at the same place.
- Emoji stay part of the text and may move within it.
- Where a comment says that words quote another entry (a button's name, a chip), use exactly the same
  words in both.
- Write `\'` and `\"` for quote marks, and `…` rather than three dots.
- Words put into a sentence (a flow or a symptom word) come as they stand: build the sentence so that
  no ending has to change.

## Regions and scripts

A region or script goes in the folder's name: `values-pt-rBR` (`words_language` `pt-BR`),
`values-b+sr+Latn` (`sr-Latn`). The never-show list is by language alone (`pt`, `sr`).

## What stays English

- The app's name, "Tidal Watch", and the arrow symbols.
- The built-in symptom, gear and flow words **as they are stored**, in backups and in the summary
  sent for tips: a backup loads in any language. Their labels on screen are translated.
- The instructions to Claude and that summary. They are for Claude, which is asked to answer in the
  app's language.
- Claude's model names, and whatever the user typed.

Date picker buttons and notification settings are Android's own, in the phone's language.
