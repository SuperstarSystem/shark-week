package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.BiometricGate
import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockState
import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.PinHasher
import dev.alinanova.tidalwatch.core.lock.WindowSettings
import dev.alinanova.tidalwatch.core.lock.locksAfter
import dev.alinanova.tidalwatch.core.lock.windowSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Whether the app may show what it holds. */
internal enum class Phase {
  /** The lock's file has not been read yet: nothing is shown. */
  UNKNOWN,
  LOCKED,
  OPEN,
}

/** What the lock works with: the file, and the three things that unit tests give fakes of. */
internal class LockParts(
    val store: LockStore,
    val hasher: PinHasher,
    val gate: BiometricGate,
    val clock: () -> Moment,
)

/**
 * The app's lock, one for each process. It is used on the main thread, which is [scope]'s; only
 * [remove] may be called from anywhere. It starts [Phase.UNKNOWN] and fails closed: whatever goes
 * wrong, the app is not opened.
 *
 * The values of [phase], [screen] and [window] are up to date as soon as a function returns, so
 * that a screen made anew right after sees them.
 */
internal class AppLock(
    private val parts: LockParts,
    private val scope: CoroutineScope,
    deleteEverything: suspend () -> Boolean,
) {
  private val phases = MutableStateFlow(Phase.UNKNOWN)
  val phase: StateFlow<Phase> = phases.asStateFlow()

  // Strictest until the file has been read.
  private val windows =
      MutableStateFlow(windowSettings(lockOn = true, hideOn = true, onLockScreen = true))
  val window: StateFlow<WindowSettings> = windows.asStateFlow()

  private val keeper = LockKeeper(parts.store, parts.clock) { refresh() }
  private val door = LockDoor(keeper, parts.hasher, parts.gate)
  private val pad = LockPad(keeper, door, scope, deleteEverything, ::open)

  /** What Settings can change. */
  val changes = LockChanges(keeper, door, parts.hasher) { phases.value == Phase.OPEN }

  val screen: StateFlow<LockState> = pad.state

  /** Whether the phone has a fingerprint or face for the option. No when that cannot be told. */
  val canOffer: Boolean
    get() = runCatching { parts.gate.canOffer() }.getOrDefault(false)

  /** What goes on in the card of Settings. */
  val card =
      LockCard(keeper, changes, CardPhone({ phases.value == Phase.OPEN }, { canOffer }), scope) {
        refresh()
      }

  private var started = false

  /** How often the app has been locked, and how often when the last file screen was opened. */
  private var locks = 0
  private var locksAtFileScreen = 0

  /**
   * Whether the app has locked since a file screen was last opened. After the process was ended
   * this counts from the start of the new one, which has locked if a lock is on.
   */
  val lockedSinceFileScreen: Boolean
    get() = locks != locksAtFileScreen

  /** When the app left the screen; null while it is on it. */
  private var left: Moment? = null

  /** How often the app has left the screen. */
  private val departures = MutableStateFlow(0)

  /** How often "start over" has been confirmed on the lock screen. */
  val startedOver: Int
    get() = pad.startedOver

  /**
   * Reads the lock's file, once. It comes after a delete that was cut short has been finished, so
   * that a lock it removes never shows; [deleteFailed] when it could not be.
   */
  fun start(deleteFailed: Boolean) {
    if (started) return
    started = true
    scope.launch {
      keeper.read()
      keeper.alone { keeper.settle() }
      if (keeper.lockOn) lock(ForgotQuestion.SURE.takeIf { deleteFailed }) else refresh(Phase.OPEN)
    }
  }

  fun fileScreenOpened() {
    locksAtFileScreen = locks
  }

  fun wentAway() {
    left = parts.clock()
    departures.value++
    if (phases.value == Phase.LOCKED) pad.dropDigits() else card.dropDigits()
  }

  /** True when the app has just been locked, so that what is on screen has to go at once. */
  fun cameBack(): Boolean {
    val since = left ?: return false
    left = null
    return when (phases.value) {
      Phase.UNKNOWN -> false
      Phase.OPEN -> {
        val locks = keeper.lockOn && locksAfter(since, parts.clock())
        if (locks) lock(asking = null)
        locks
      }
      Phase.LOCKED -> {
        shownAgain()
        false
      }
    }
  }

  fun onEvent(event: LockEvent) {
    if (phases.value == Phase.LOCKED) pad.onEvent(event)
  }

  /**
   * Runs [block] once the app is open: at once if it is. Not at all if the app leaves the screen
   * before that, or is not on it.
   */
  fun whenOpen(block: () -> Unit) {
    scope.launch {
      if (left != null) return@launch
      val before = departures.value
      combine(phases, departures) { phase, gone -> phase == Phase.OPEN || gone != before }
          .first { it }
      if (departures.value == before) block()
    }
  }

  /**
   * The last step of "Delete everything": the file, then both keys. A failure throws. When all are
   * gone, an app that locked while this ran opens: nothing would open a lock that has no PIN and no
   * fingerprint or face.
   */
  suspend fun remove() {
    keeper.remove {
      parts.hasher.delete()
      parts.gate.delete()
    }
    scope.launch {
      if (phases.value == Phase.LOCKED && !keeper.lockOn) pad.open(byBiometric = false)
    }
  }

  private fun shownAgain() {
    scope.launch {
      // A file that could not be read is tried again each time.
      if (!keeper.readable) {
        keeper.read()
        if (!keeper.lockOn) {
          refresh(Phase.OPEN)
          return@launch
        }
      }
      keeper.alone { keeper.settle() }
      pad.shown()
    }
  }

  private fun lock(asking: ForgotQuestion?) {
    locks++
    changes.dropProof()
    card.lock()
    pad.locked(asking)
    refresh(Phase.LOCKED)
    // Read while away, the prompt waits for the app to be back.
    if (left == null) pad.shown()
  }

  private fun open(byBiometric: Boolean) {
    // A proof given to a system screen is fresh, however long that screen was up.
    if (byBiometric && left != null) left = parts.clock()
    refresh(Phase.OPEN)
  }

  /**
   * Sets the window and the card after a change of the lock, and first the phase when there is a
   * [next] one. A change from [remove], on another thread, must never write the phase. A PIN being
   * set or asked for in Settings counts as the lock screen does.
   */
  private fun refresh(next: Phase? = null) {
    if (next != null) phases.value = next
    card.stored()
    windows.value =
        windowSettings(
            lockOn = keeper.lockOn,
            hideOn = keeper.record.hide,
            onLockScreen = phases.value != Phase.OPEN || card.state.value.sheet != null,
        )
  }
}
