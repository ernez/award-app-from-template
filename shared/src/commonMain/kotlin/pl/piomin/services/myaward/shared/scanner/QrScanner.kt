package pl.piomin.services.myaward.shared.scanner

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Camera preview that scans QR codes and delivers each outcome through a callback. This is the
 * abstraction behind which KScan 0.10.0 sits; a CameraX and ML Kit (Android) plus AVFoundation
 * (iOS) implementation must fit the same shape (D-11). It carries no KScan type.
 */
interface QrScanner {
    /**
     * Renders the preview and keeps scanning while it is in the composition. [onResult] may be
     * called repeatedly; the caller decides when to stop showing the preview.
     */
    @Composable
    fun Preview(
        modifier: Modifier = Modifier,
        onResult: (ScanResult) -> Unit,
    )
}
