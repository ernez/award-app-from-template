package pl.piomin.services.myaward.shared.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.resources.Res
import pl.piomin.services.myaward.shared.resources.app_name
import pl.piomin.services.myaward.shared.resources.app_name_customer
import pl.piomin.services.myaward.shared.resources.app_name_shopper
import pl.piomin.services.myaward.shared.resources.audience_administrators
import pl.piomin.services.myaward.shared.resources.audience_companies
import pl.piomin.services.myaward.shared.resources.audience_customers
import pl.piomin.services.myaward.shared.resources.audience_shoppers
import pl.piomin.services.myaward.shared.resources.failed_forbidden
import pl.piomin.services.myaward.shared.resources.failed_malformed
import pl.piomin.services.myaward.shared.resources.failed_network
import pl.piomin.services.myaward.shared.resources.failed_unauthorized
import pl.piomin.services.myaward.shared.resources.failed_unknown
import pl.piomin.services.myaward.shared.resources.role_admin
import pl.piomin.services.myaward.shared.resources.role_company
import pl.piomin.services.myaward.shared.resources.role_customer
import pl.piomin.services.myaward.shared.resources.role_shopper
import pl.piomin.services.myaward.shared.session.SessionState
import pl.piomin.services.myaward.shared.session.SessionViewModel
import pl.piomin.services.myaward.shared.uimodel.SessionUiModel
import pl.piomin.services.myaward.shared.uimodel.UiMessage

/**
 * The whole Phase 1 mobile experience of one app (D-03): sign-in, profile, the refused-role
 * screen and the failure screen. Both apps host exactly this composable and pass their [role].
 *
 * It collects the session state with lifecycle awareness, picks up a stored session once when the
 * session is still signed out, and renders [SessionUiModel.from] of the state; it owns no logic.
 *
 * [signedInSlot] is rendered on the profile screen below the profile details, so an app can offer
 * something to a signed-in user (the Shopper app adds its scanner test entry); it is empty by default.
 */
@Composable
fun AppRoot(
    viewModel: SessionViewModel,
    role: Role,
    signedInSlot: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Keyed on the view model, which survives rotation: a rotation while signed in does not reload.
    LaunchedEffect(viewModel) {
        if (viewModel.state.value is SessionState.SignedOut) viewModel.restore()
    }
    AppContent(
        screen = SessionUiModel.from(state),
        appName = UiMessage.appName(role),
        onSignIn = viewModel::signIn,
        onSignOut = viewModel::signOut,
        // A stored session is picked up without the browser; with none stored this lands on sign-in.
        onRetry = viewModel::restore,
        signedInSlot = signedInSlot,
    )
}

/** Stateless renderer of one screen model; previews and [AppRoot] both call it. */
@Composable
internal fun AppContent(
    screen: SessionUiModel.Screen,
    appName: UiMessage,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onRetry: () -> Unit,
    signedInSlot: @Composable () -> Unit = {},
) {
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
                Text(
                    text = appName.text(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                when (screen) {
                    is SessionUiModel.Screen.SignIn -> SignInScreen(screen, onSignIn)
                    is SessionUiModel.Screen.Profile -> ProfileScreen(screen, onSignOut, signedInSlot)
                    // Another account starts a fresh sign-in; the session layer already ended the provider session.
                    is SessionUiModel.Screen.Refused -> RefusedScreen(screen, onTryAnother = onSignIn)
                    is SessionUiModel.Screen.Failure -> FailureScreen(screen, onRetry)
                }
            }
        }
    }
}

/**
 * Screen heading: marked as a heading for screen readers and given input focus when the screen
 * appears, so a screen change is announced starting at its title.
 */
@Composable
internal fun ScreenHeading(
    text: String,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: IllegalStateException) {
            // The heading is not attached (for example in a preview); focus is a convenience only.
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        modifier =
            modifier
                .focusRequester(focusRequester)
                .focusable()
                .semantics { heading() },
    )
}

/** The localized text of a [UiMessage]; the only place that maps message keys to resources. */
@Composable
internal fun UiMessage.text(): String =
    stringResource(
        when (this) {
            UiMessage.APP_NAME -> Res.string.app_name
            UiMessage.APP_NAME_CUSTOMER -> Res.string.app_name_customer
            UiMessage.APP_NAME_SHOPPER -> Res.string.app_name_shopper
            UiMessage.ROLE_ADMIN -> Res.string.role_admin
            UiMessage.ROLE_COMPANY -> Res.string.role_company
            UiMessage.ROLE_SHOPPER -> Res.string.role_shopper
            UiMessage.ROLE_CUSTOMER -> Res.string.role_customer
            UiMessage.AUDIENCE_ADMINISTRATORS -> Res.string.audience_administrators
            UiMessage.AUDIENCE_COMPANIES -> Res.string.audience_companies
            UiMessage.AUDIENCE_SHOPPERS -> Res.string.audience_shoppers
            UiMessage.AUDIENCE_CUSTOMERS -> Res.string.audience_customers
            UiMessage.FAILED_NETWORK -> Res.string.failed_network
            UiMessage.FAILED_UNAUTHORIZED -> Res.string.failed_unauthorized
            UiMessage.FAILED_FORBIDDEN -> Res.string.failed_forbidden
            UiMessage.FAILED_MALFORMED -> Res.string.failed_malformed
            UiMessage.FAILED_UNKNOWN -> Res.string.failed_unknown
        },
    )
