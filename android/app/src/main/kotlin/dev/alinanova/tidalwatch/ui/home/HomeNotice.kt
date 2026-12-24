package dev.alinanova.tidalwatch.ui.home

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * A sentence that Home shows above everything until it is read: [stands] while it is to be shown,
 * and [dismiss] for the user's "OK".
 */
class HomeNotice(val stands: Flow<Boolean> = flowOf(false), val dismiss: () -> Unit = {})
