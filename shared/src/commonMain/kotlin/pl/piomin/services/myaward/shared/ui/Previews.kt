package pl.piomin.services.myaward.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import pl.piomin.services.myaward.shared.uimodel.SessionUiModel
import pl.piomin.services.myaward.shared.uimodel.UiMessage

// One preview per screen state. Names and emails are fictional.

@Composable
private fun PreviewOf(screen: SessionUiModel.Screen) {
    AppContent(
        screen = screen,
        appName = UiMessage.APP_NAME_CUSTOMER,
        onSignIn = {},
        onSignOut = {},
        onRetry = {},
    )
}

@Preview
@Composable
private fun SignInIdlePreview() = PreviewOf(SessionUiModel.Screen.SignIn(busy = false, error = null))

@Preview
@Composable
private fun SignInBusyPreview() = PreviewOf(SessionUiModel.Screen.SignIn(busy = true, error = null))

@Preview
@Composable
private fun SignInErrorPreview() = PreviewOf(SessionUiModel.Screen.SignIn(busy = false, error = UiMessage.FAILED_UNKNOWN))

@Preview
@Composable
private fun ProfileWithEmailPreview() =
    PreviewOf(
        SessionUiModel.Screen.Profile(
            displayName = "Ana Example",
            email = "ana@example.test",
            roles = listOf(UiMessage.ROLE_CUSTOMER),
        ),
    )

@Preview
@Composable
private fun ProfileWithoutEmailPreview() =
    PreviewOf(
        SessionUiModel.Screen.Profile(
            displayName = "Ana Example",
            email = null,
            roles = listOf(UiMessage.ROLE_SHOPPER, UiMessage.ROLE_CUSTOMER),
        ),
    )

@Preview
@Composable
private fun RefusedPreview() =
    PreviewOf(
        SessionUiModel.Screen.Refused(
            audience = UiMessage.AUDIENCE_CUSTOMERS,
            actualRoles = listOf(UiMessage.ROLE_SHOPPER),
        ),
    )

@Preview
@Composable
private fun FailurePreview() = PreviewOf(SessionUiModel.Screen.Failure(UiMessage.FAILED_NETWORK))
