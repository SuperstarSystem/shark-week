package dev.alinanova.tidalwatch.ui.shell

import dev.alinanova.tidalwatch.ui.common.Failure

/** A failure still to be said, and [said] once it has been on the screen. */
class ShellNotice(val failure: Failure?, val said: (Failure) -> Unit)
