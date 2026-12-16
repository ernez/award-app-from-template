package pl.piomin.services.myaward.shopper.scanner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ncgroup.kscan.BarcodeFormat
import org.ncgroup.kscan.BarcodeResult
import org.ncgroup.kscan.ScannerView
import pl.piomin.services.myaward.shared.scanner.QrScanner
import pl.piomin.services.myaward.shared.scanner.ScanResult
import kotlin.time.Duration.Companion.milliseconds

/**
 * [QrScanner] over KScan 0.10.0 (zxing-cpp on Android, AVFoundation on iOS), restricted to QR codes.
 * This is the only class that names a KScan type; if the library fails on real receipt paper, a
 * CameraX and ML Kit implementation replaces it behind the same interface (D-11).
 *
 * KScan stops after the first match and holds the frame. To honour the interface contract of
 * continuous scanning, the preview is restarted shortly after each decoded code; the repeats this
 * produces are suppressed by the scanner test view model, not here.
 *
 * KScan does not request the camera permission and never reports it as missing; the screen asks
 * for it through [rememberCameraPermission] before it shows this preview, so the scanner never
 * emits [ScanResult.PermissionDenied] itself.
 */
class KScanQrScanner : QrScanner {
    @Composable
    override fun Preview(
        modifier: Modifier,
        onResult: (ScanResult) -> Unit,
    ) {
        val latestOnResult by rememberUpdatedState(onResult)
        val scope = rememberCoroutineScope()
        var session by remember { mutableIntStateOf(0) }

        // A new key rebuilds the KScan preview, which reopens the camera after a decoded code.
        key(session) {
            ScannerView(
                codeTypes = listOf(BarcodeFormat.FORMAT_QR_CODE),
                modifier = modifier,
                result = { outcome ->
                    when (outcome) {
                        is BarcodeResult.OnSuccess -> {
                            val barcode = outcome.barcode
                            latestOnResult(ScanResult.Decoded(barcode.data, barcode.format.name.removePrefix("FORMAT_")))
                            scope.launch {
                                delay(RESTART_DELAY)
                                session++
                            }
                        }
                        // Only the exception type is passed on: its message could echo decoded content.
                        is BarcodeResult.OnFailed ->
                            latestOnResult(ScanResult.Failed(outcome.exception::class.simpleName ?: "scanner failure"))
                    }
                },
            )
        }
    }

    private companion object {
        val RESTART_DELAY = 700.milliseconds
    }
}
