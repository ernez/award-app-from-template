package pl.piomin.services.myaward.shopper.scanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import pl.piomin.services.myaward.shared.scanner.QrScanner
import pl.piomin.services.myaward.shared.scanner.ScanResult
import pl.piomin.services.myaward.shared.scanner.ScannerMessage
import pl.piomin.services.myaward.shared.scanner.ScannerTestState
import pl.piomin.services.myaward.shared.scanner.ScannerTestViewModel
import pl.piomin.services.myaward.shared.ui.AppDimensions
import pl.piomin.services.myaward.shared.ui.AppTheme
import pl.piomin.services.myaward.shopper.resources.Res
import pl.piomin.services.myaward.shopper.resources.scanner_test_back
import pl.piomin.services.myaward.shopper.resources.scanner_test_clear
import pl.piomin.services.myaward.shopper.resources.scanner_test_copy
import pl.piomin.services.myaward.shopper.resources.scanner_test_count_label
import pl.piomin.services.myaward.shopper.resources.scanner_test_error_failed
import pl.piomin.services.myaward.shopper.resources.scanner_test_format_label
import pl.piomin.services.myaward.shopper.resources.scanner_test_heading
import pl.piomin.services.myaward.shopper.resources.scanner_test_hint
import pl.piomin.services.myaward.shopper.resources.scanner_test_payload_label
import pl.piomin.services.myaward.shopper.resources.scanner_test_permission_explanation
import pl.piomin.services.myaward.shopper.resources.scanner_test_permission_grant
import pl.piomin.services.myaward.shopper.resources.scanner_test_permission_heading
import pl.piomin.services.myaward.shopper.resources.scanner_test_waiting

/**
 * Throwaway scanner test screen (D-03): shows the raw payload and format of the last QR code read.
 * It is reachable only from the signed-in Shopper app and is replaced in Phase 3.
 *
 * The payload may contain buyer data: it is shown on screen only, never logged, and copied to the
 * clipboard only when the user taps the copy button (T-01-40). The caller forgets the payload when
 * the screen is left for good (Back or the session ending); a rotation keeps a held scan.
 */
@Composable
fun ScannerTestScreen(
    viewModel: ScannerTestViewModel,
    scanner: QrScanner,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permission = rememberCameraPermission()

    // The screen is recomposed from scratch on a rotation; the view model keeps the state, and
    // the permission result decides what it shows. Forgetting the payload is the caller's job
    // when the screen is really left (ScannerTestViewModel.leave).
    LaunchedEffect(permission.granted) { viewModel.onPermission(permission.granted) }

    AppTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier =
                    Modifier
                        .safeContentPadding()
                        .padding(AppDimensions.spacingLarge)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppDimensions.spacingMedium),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = AppDimensions.minTouchTarget)) {
                        Text(stringResource(Res.string.scanner_test_back))
                    }
                }
                Text(
                    text = stringResource(Res.string.scanner_test_heading),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                // One preview call site for Scanning and Result, so the camera is not reopened when a code is read.
                val error =
                    when (val shown = state) {
                        is ScannerTestState.Scanning -> shown.error
                        is ScannerTestState.Result -> shown.error
                        else -> null
                    }
                // KScan neither requests nor checks the permission, so the preview is mounted only when it
                // is granted, regardless of what the held state says for the frame before the effect runs.
                if (permission.granted && (state is ScannerTestState.Scanning || state is ScannerTestState.Result)) {
                    ScanningContent(scanner, viewModel::onScan, error)
                }
                when (val shown = state) {
                    is ScannerTestState.Idle -> Unit
                    is ScannerTestState.NeedsPermission -> PermissionExplanation(onGrant = permission.request)
                    is ScannerTestState.Scanning ->
                        Text(
                            text = stringResource(Res.string.scanner_test_waiting),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    is ScannerTestState.Result -> ResultContent(shown, onClear = viewModel::clear)
                }
            }
        }
    }
}

@Composable
private fun ScanningContent(
    scanner: QrScanner,
    onScan: (ScanResult) -> Unit,
    error: ScannerMessage?,
) {
    Text(text = stringResource(Res.string.scanner_test_hint), style = MaterialTheme.typography.bodyMedium)
    scanner.Preview(modifier = Modifier.fillMaxWidth().aspectRatio(1f), onResult = onScan)
    if (error != null) {
        Text(
            text = stringResource(error.toResource()),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun ResultContent(
    result: ScannerTestState.Result,
    onClear: () -> Unit,
) {
    // LocalClipboardManager is the one clipboard API with a plain-text setter in common code on both targets in
    // Compose Multiplatform 1.13.0 (LocalClipboard needs a platform ClipEntry); it is deprecated but works.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.spacingSmall)) {
        Text(text = stringResource(Res.string.scanner_test_payload_label), style = MaterialTheme.typography.labelMedium)
        SelectionContainer {
            Text(text = result.payload, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = "${stringResource(Res.string.scanner_test_format_label)}: ${result.format}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "${stringResource(Res.string.scanner_test_count_label)}: ${result.count}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.spacingMedium)) {
            // The payload reaches the clipboard only here, on an explicit tap.
            Button(
                onClick = { clipboard.setText(AnnotatedString(result.payload)) },
                modifier = Modifier.heightIn(min = AppDimensions.minTouchTarget),
            ) {
                Text(stringResource(Res.string.scanner_test_copy))
            }
            OutlinedButton(onClick = onClear, modifier = Modifier.heightIn(min = AppDimensions.minTouchTarget)) {
                Text(stringResource(Res.string.scanner_test_clear))
            }
        }
    }
}

@Composable
private fun PermissionExplanation(onGrant: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.spacingMedium)) {
        Text(
            text = stringResource(Res.string.scanner_test_permission_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.scanner_test_permission_explanation),
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = onGrant, modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minTouchTarget)) {
            Text(stringResource(Res.string.scanner_test_permission_grant))
        }
    }
}

private fun ScannerMessage.toResource() =
    when (this) {
        ScannerMessage.SCAN_FAILED -> Res.string.scanner_test_error_failed
    }
