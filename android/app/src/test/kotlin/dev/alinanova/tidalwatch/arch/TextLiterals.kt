package dev.alinanova.tidalwatch.arch

/*
 * Finds words written into the screens' code. Every word on a screen comes from strings.xml or
 * from :core, so a literal handed to a text composable, or to a parameter that holds text, is a
 * slip.
 */

private val TEXT_GOES_HERE =
    Regex(
        """\b(?:Basic)?Text\s*\(|""" +
            """\b(?:contentDescription|stateDescription|onClickLabel|paneTitle|title|intro|""" +
            """okLabel|label|placeholder|text)\s*=(?!=)"""
    )

/** An animation's label is a name for the tools, not a word on the screen. */
private val ANIMATION_CALL =
    Regex(
        """(?:rememberInfiniteTransition|updateTransition|animate\w*)\s*\((?:[^()]|\([^()]*\))*$"""
    )

/** The lines of [code], which has no comments, where a string literal is used as text. */
fun textLiterals(code: String): List<Int> =
    TEXT_GOES_HERE.findAll(code)
        .filterNot { ANIMATION_CALL.containsMatchIn(code.take(it.range.first)) }
        .filter { argumentHasLiteral(code, it.range.last + 1) }
        .map { code.take(it.range.first).count { char -> char == '\n' } + 1 }
        .distinct()
        .toList()

/** Whether the argument that starts at [from] has a string in it that is not empty. */
private fun argumentHasLiteral(code: String, from: Int): Boolean {
  var depth = 0
  var started = false
  var found: Boolean? = null
  var at = from
  while (found == null && at < code.length) {
    val char = code[at]
    if (char in "({[") depth++
    if (char in ")}]") depth--
    val over = depth < 0 || depth == 0 && (char == ',' || char == '\n' && started)
    if (char == '"') found = code.getOrNull(at + 1) != '"' else if (over) found = false
    started = started || !char.isWhitespace()
    at++
  }
  return found == true
}
