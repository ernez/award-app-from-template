package pl.piomin.services.myaward.shared.fakes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import pl.piomin.services.myaward.shared.scanner.QrScanner
import pl.piomin.services.myaward.shared.scanner.ScanResult

/** [QrScanner] without a camera: [emit] delivers a scripted [ScanResult] to the callback the screen registered. */
class FakeQrScanner : QrScanner {
    private var callback: ((ScanResult) -> Unit)? = null

    val isShowing: Boolean get() = callback != null

    @Composable
    override fun Preview(modifier: Modifier, onResult: (ScanResult) -> Unit) {
        DisposableEffect(onResult) {
            callback = onResult
            onDispose { callback = null }
        }
    }

    fun emit(result: ScanResult) {
        val target = checkNotNull(callback) { "no scanner preview is showing" }
        target(result)
    }
}
