package pl.piomin.services.myaward.shopper

import androidx.compose.runtime.Composable
import pl.piomin.services.myaward.shared.auth.AppIdentity
import pl.piomin.services.myaward.shared.session.SessionViewModel
import pl.piomin.services.myaward.shared.ui.AppRoot

/**
 * The Shopper app (D-01): the shared sign-in experience, restricted to the shopper role (D-02).
 * [AppRoot] brings its own theme, so this composable only fixes the role of the app.
 */
@Composable
fun ShopperApp(viewModel: SessionViewModel) {
    AppRoot(viewModel = viewModel, role = AppIdentity.SHOPPER.role)
}
