package pl.piomin.services.myaward.shared.scanner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class ScannerTestViewModelTest {
    private class FakeClock(var current: Instant = Instant.fromEpochMilliseconds(1_000_000)) : Clock {
        override fun now(): Instant = current

        fun advanceMillis(millis: Long) {
            current = Instant.fromEpochMilliseconds(current.toEpochMilliseconds() + millis)
        }
    }

    private val clock = FakeClock()
    private val viewModel = ScannerTestViewModel(clock = clock, suppressionWindow = 1_500.milliseconds)

    private fun decoded(
        payload: String,
        format: String = "QR_CODE",
    ) = ScanResult.Decoded(payload, format)

    private fun result(): ScannerTestState.Result = assertIs(viewModel.state.value)

    @Test
    fun `initial state is idle`() {
        assertSame(ScannerTestState.Idle, viewModel.state.value)
    }

    @Test
    fun `permission denied gives needs permission and granting moves to scanning`() {
        viewModel.onPermission(granted = false)
        assertSame(ScannerTestState.NeedsPermission, viewModel.state.value)

        viewModel.onPermission(granted = true)
        assertEquals(ScannerTestState.Scanning(), viewModel.state.value)
    }

    @Test
    fun `the first decoded result gives a result with payload format and count one`() {
        viewModel.onPermission(granted = true)

        viewModel.onScan(decoded("https://suf.example/v?vl=ABC", "QR_CODE"))

        val shown = result()
        assertEquals("https://suf.example/v?vl=ABC", shown.payload)
        assertEquals("QR_CODE", shown.format)
        assertEquals(1, shown.count)
        assertEquals(null, shown.error)
    }

    @Test
    fun `the same payload within the window does not change the count`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        clock.advanceMillis(1_000)
        viewModel.onScan(decoded("A"))

        assertEquals(1, result().count)
    }

    @Test
    fun `the same payload held in view keeps being suppressed while repeats keep coming`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        repeat(5) {
            clock.advanceMillis(1_000)
            viewModel.onScan(decoded("A"))
        }

        assertEquals(1, result().count)
    }

    @Test
    fun `the same payload after the window increments the count`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        clock.advanceMillis(1_501)
        viewModel.onScan(decoded("A"))

        assertEquals(2, result().count)
    }

    @Test
    fun `a different payload increments the count and replaces the payload`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A", "QR_CODE"))

        clock.advanceMillis(10)
        viewModel.onScan(decoded("B", "DATA_MATRIX"))

        val shown = result()
        assertEquals("B", shown.payload)
        assertEquals("DATA_MATRIX", shown.format)
        assertEquals(2, shown.count)
    }

    @Test
    fun `a clock that moved backwards does not suppress a repeat forever`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        clock.advanceMillis(-60_000)
        viewModel.onScan(decoded("A"))

        assertEquals(2, result().count)
    }

    @Test
    fun `a failed result keeps the last good result and records the error key`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        viewModel.onScan(ScanResult.Failed("camera busy: A"))

        val shown = result()
        assertEquals("A", shown.payload)
        assertEquals(1, shown.count)
        assertEquals(ScannerMessage.SCAN_FAILED, shown.error)
    }

    @Test
    fun `a failure before any result stays in scanning with the error key`() {
        viewModel.onPermission(granted = true)

        viewModel.onScan(ScanResult.Failed("no camera"))

        assertEquals(ScannerTestState.Scanning(ScannerMessage.SCAN_FAILED), viewModel.state.value)
    }

    @Test
    fun `the next good scan clears the recorded error`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(ScanResult.Failed("glitch"))

        viewModel.onScan(decoded("A"))

        assertEquals(null, result().error)
    }

    @Test
    fun `permission denied from the scanner gives needs permission and drops the payload`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        viewModel.onScan(ScanResult.PermissionDenied)

        assertSame(ScannerTestState.NeedsPermission, viewModel.state.value)
    }

    @Test
    fun `clear resets to scanning without a payload`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        viewModel.clear()

        assertEquals(ScannerTestState.Scanning(), viewModel.state.value)
    }

    @Test
    fun `clear drops a recorded scan error and keeps scanning`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(ScanResult.Failed("glitch"))

        viewModel.clear()

        assertEquals(ScannerTestState.Scanning(), viewModel.state.value)
    }

    @Test
    fun `clear never starts scanning without the camera permission`() {
        viewModel.onPermission(granted = false)

        viewModel.clear()

        assertSame(ScannerTestState.NeedsPermission, viewModel.state.value)
    }

    @Test
    fun `clear before the permission was reported stays idle`() {
        viewModel.clear()

        assertSame(ScannerTestState.Idle, viewModel.state.value)
    }

    @Test
    fun `leaving while the permission is denied does not turn into scanning on the next visit`() {
        viewModel.onPermission(granted = false)

        viewModel.leave()

        // The state a re-entered screen composes with: no preview until the permission result arrives.
        assertSame(ScannerTestState.Idle, viewModel.state.value)
        viewModel.onPermission(granted = false)
        assertSame(ScannerTestState.NeedsPermission, viewModel.state.value)
    }

    @Test
    fun `leaving forgets the payload and a re-entry with permission starts a fresh scan`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        viewModel.leave()

        assertSame(ScannerTestState.Idle, viewModel.state.value)
        viewModel.onPermission(granted = true)
        assertEquals(ScannerTestState.Scanning(), viewModel.state.value)
        viewModel.onScan(decoded("A"))
        assertEquals(1, result().count)
    }

    @Test
    fun `a rotation keeps a held scan because the screen reports the permission again`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))
        val held = result()

        // Rotation recomposes the screen, which reports the (unchanged) permission once more.
        viewModel.onPermission(granted = true)

        assertEquals(held, viewModel.state.value)
    }

    @Test
    fun `a permission revoked while a scan is held drops the scan`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        viewModel.onPermission(granted = false)

        assertSame(ScannerTestState.NeedsPermission, viewModel.state.value)
    }

    @Test
    fun `after clear the same payload counts as a first scan again`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))
        viewModel.clear()

        viewModel.onScan(decoded("A"))

        assertEquals(1, result().count)
    }

    @Test
    fun `only the single last payload is exposed`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("first-payload-with-buyer-data"))
        clock.advanceMillis(5_000)
        viewModel.onScan(decoded("second-payload"))

        val shown = result()
        assertEquals("second-payload", shown.payload)
        assertFalse(shown.toString().contains("first-payload-with-buyer-data"))
    }

    @Test
    fun `the state text never contains the payload`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("secret-buyer-payload"))

        assertFalse(viewModel.state.value.toString().contains("secret-buyer-payload"))
    }

    @Test
    fun `a decoded result is ignored while the camera permission is missing`() {
        viewModel.onPermission(granted = false)

        viewModel.onScan(decoded("A"))

        assertSame(ScannerTestState.NeedsPermission, viewModel.state.value)
    }

    @Test
    fun `a decoded result is ignored before the permission was reported`() {
        viewModel.onScan(decoded("A"))

        assertSame(ScannerTestState.Idle, viewModel.state.value)
    }

    @Test
    fun `granting again keeps the shown result`() {
        viewModel.onPermission(granted = true)
        viewModel.onScan(decoded("A"))

        viewModel.onPermission(granted = true)

        assertTrue(viewModel.state.value is ScannerTestState.Result)
        assertEquals(1, result().count)
    }
}
