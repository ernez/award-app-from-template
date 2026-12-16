package pl.piomin.services.myaward.shopper

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import pl.piomin.services.myaward.shared.auth.AppIdentity
import pl.piomin.services.myaward.shared.scanner.QrScanner
import pl.piomin.services.myaward.shared.scanner.ScannerTestViewModel
import pl.piomin.services.myaward.shared.session.SessionState
import pl.piomin.services.myaward.shared.session.SessionViewModel
import pl.piomin.services.myaward.shared.ui.AppRoot
import pl.piomin.services.myaward.shopper.resources.Res
import pl.piomin.services.myaward.shopper.resources.scanner_test_entry
import pl.piomin.services.myaward.shopper.scanner.ScannerTestScreen

/**
 * The Shopper app (D-01): the shared sign-in experience, restricted to the shopper role (D-02),
 * plus the throwaway scanner test screen. The test screen is reachable only through the signed-in
 * slot of the profile screen; when the session ends it is closed (D-03, no navigation library).
 */
@Composable
fun ShopperApp(viewModel: SessionViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val signedIn = state is SessionState.SignedIn
    var scannerOpen by rememberSaveable { mutableStateOf(false) }
    // Activity-scoped: it survives a rotation, which keeps a held scan. Leaving the screen for good
    // (Back, or the session ending) is the only place the payload is forgotten (closeScanner).
    val scannerViewModel: ScannerTestViewModel = koinViewModel()
    val closeScanner = {
        scannerViewModel.leave()
        scannerOpen = false
    }

    // A session that ends while the scanner is open must not reopen it at the next sign-in.
    LaunchedEffect(signedIn) { if (!signedIn) closeScanner() }

    if (scannerOpen && signedIn) {
        ScannerTestScreen(
            viewModel = scannerViewModel,
            scanner = koinInject<QrScanner>(),
            onBack = closeScanner,
        )
    } else {
        AppRoot(
            viewModel = viewModel,
            role = AppIdentity.SHOPPER.role,
            signedInSlot = {
                OutlinedButton(onClick = { scannerOpen = true }) {
                    Text(stringResource(Res.string.scanner_test_entry))
                }
            },
        )
    }
}
