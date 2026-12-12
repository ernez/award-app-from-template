package pl.piomin.services.myaward.shared.scanner

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * State machine of the throwaway scanner test screen (D-03, D-11). It turns the permission result
 * and the [ScanResult]s of a [QrScanner] into a [ScannerTestState].
 *
 * A scanner reports the same code many times while it stays in view. A payload equal to the one
 * shown is not counted again while it keeps being seen within [suppressionWindow] of its last
 * sighting (a sliding window, so a code held steadily in view stays at one scan); after a gap
 * longer than the window, or for a different payload, the scan counts and replaces the payload.
 * A clock that moved backwards counts as a gap, so a repeat is never suppressed indefinitely.
 *
 * Only the last payload is held; nothing is logged and no history exists (T-01-40). The view model
 * outlives the screen's composition (it survives a rotation, which keeps a held scan); [leave] is
 * what forgets the payload when the screen is closed.
 */
class ScannerTestViewModel(
    private val clock: Clock = Clock.System,
    private val suppressionWindow: Duration = DEFAULT_SUPPRESSION_WINDOW,
) : ViewModel() {
    private val mutableState = MutableStateFlow<ScannerTestState>(ScannerTestState.Idle)

    val state: StateFlow<ScannerTestState> = mutableState.asStateFlow()

    /** The camera permission result: granting starts scanning, denying shows the explanation. */
    fun onPermission(granted: Boolean) {
        mutableState.update { current ->
            when {
                !granted -> ScannerTestState.NeedsPermission
                current is ScannerTestState.Idle || current is ScannerTestState.NeedsPermission -> ScannerTestState.Scanning()
                else -> current
            }
        }
    }

    /** One outcome of the scanner preview. Ignored while the camera permission is not granted. */
    fun onScan(scan: ScanResult) {
        mutableState.update { current ->
            if (current is ScannerTestState.Idle || current is ScannerTestState.NeedsPermission) return@update current
            when (scan) {
                is ScanResult.Decoded -> decoded(current, scan)
                // The diagnostic text of a failure is dropped: it could echo decoded content.
                is ScanResult.Failed -> failed(current)
                is ScanResult.PermissionDenied -> ScannerTestState.NeedsPermission
            }
        }
    }

    /**
     * The user's "Clear" action: forgets the last payload and any recorded error and keeps scanning.
     * It never changes the permission-driven phase: without the camera permission the state stays
     * [ScannerTestState.Idle] or [ScannerTestState.NeedsPermission].
     */
    fun clear() {
        mutableState.update { current ->
            when (current) {
                is ScannerTestState.Result, is ScannerTestState.Scanning -> ScannerTestState.Scanning()
                is ScannerTestState.Idle, is ScannerTestState.NeedsPermission -> current
            }
        }
    }

    /**
     * Called when the screen is really left (Back, or the session ended), not when it is only
     * recreated by a configuration change such as a rotation: forgets the payload and returns to
     * [ScannerTestState.Idle], so the next visit starts from the then-current camera permission
     * ([onPermission]) and never shows the camera preview before that result is known.
     */
    fun leave() {
        mutableState.value = ScannerTestState.Idle
    }

    private fun decoded(
        current: ScannerTestState,
        scan: ScanResult.Decoded,
    ): ScannerTestState {
        val now = clock.now()
        if (current is ScannerTestState.Result && current.payload == scan.text && current.format == scan.format) {
            val gap = now - current.seenAt
            val repeat = gap >= Duration.ZERO && gap < suppressionWindow
            return ScannerTestState.Result(
                payload = current.payload,
                format = current.format,
                count = if (repeat) current.count else current.count + 1,
                seenAt = now,
            )
        }
        val previousCount = (current as? ScannerTestState.Result)?.count ?: 0
        return ScannerTestState.Result(payload = scan.text, format = scan.format, count = previousCount + 1, seenAt = now)
    }

    private fun failed(current: ScannerTestState): ScannerTestState =
        when (current) {
            is ScannerTestState.Result ->
                ScannerTestState.Result(current.payload, current.format, current.count, current.seenAt, ScannerMessage.SCAN_FAILED)
            else -> ScannerTestState.Scanning(ScannerMessage.SCAN_FAILED)
        }

    companion object {
        val DEFAULT_SUPPRESSION_WINDOW: Duration = 1_500.milliseconds
    }
}
