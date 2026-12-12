package pl.piomin.services.myaward.customer

import androidx.compose.runtime.Composable
import pl.piomin.services.myaward.shared.auth.AppIdentity
import pl.piomin.services.myaward.shared.session.SessionViewModel
import pl.piomin.services.myaward.shared.ui.AppRoot

/**
 * The Customer app (D-01): the shared sign-in experience restricted to the customer role (D-02).
 * [AppRoot] applies the shared theme and shows sign-in, the profile read from the server, or the
 * refusal screen naming Customers when another role signs in. There is no signed-in slot: Phase 1
 * adds nothing to the profile for customers.
 */
@Composable
fun CustomerApp(viewModel: SessionViewModel) {
    AppRoot(viewModel = viewModel, role = AppIdentity.CUSTOMER.role)
}
