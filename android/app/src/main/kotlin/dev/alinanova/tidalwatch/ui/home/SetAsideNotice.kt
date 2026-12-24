package dev.alinanova.tidalwatch.ui.home

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * The sentence that the logs could not be opened: [stands] while it is to be shown, and [dismiss]
 * for the user's "OK".
 */
class SetAsideNotice(val stands: Flow<Boolean> = flowOf(false), val dismiss: () -> Unit = {})
