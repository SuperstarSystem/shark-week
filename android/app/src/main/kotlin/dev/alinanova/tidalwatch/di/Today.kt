package dev.alinanova.tidalwatch.di

import androidx.lifecycle.Lifecycle
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest

/**
 * Today's date: at once, again at each midnight, and after [toFront] if it is another day by then.
 * The wait for midnight does not count the time the phone sleeps, and the clock or the time zone
 * may be changed while the app is away; coming to the front covers both.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun todayFlow(now: () -> ZonedDateTime, toFront: Flow<Unit>): Flow<LocalDate> =
    toFront
        .onStart { emit(Unit) }
        .transformLatest {
          while (true) {
            val time = now()
            val date = time.toLocalDate()
            emit(date)
            // The start of the next day is not always 24 hours away, or at 00:00.
            val midnight = date.plusDays(1).atStartOfDay(time.zone)
            // Rounded up, so as not to wake just before it.
            delay(Duration.between(time, midnight).toMillis() + 1)
          }
        }
        .distinctUntilChanged()

/** Emits each time this leaves the screen, having been on it. */
internal fun Lifecycle.toBack(): Flow<Unit> =
    currentStateFlow
        .map { it.isAtLeast(Lifecycle.State.STARTED) }
        .distinctUntilChanged()
        .drop(1)
        .filter { !it }
        .map {}

/** Emits each time this comes to the front, and at once if it is there. */
internal fun Lifecycle.toFront(): Flow<Unit> =
    currentStateFlow
        .map { it.isAtLeast(Lifecycle.State.STARTED) }
        .distinctUntilChanged()
        .filter { it }
        .map {}
