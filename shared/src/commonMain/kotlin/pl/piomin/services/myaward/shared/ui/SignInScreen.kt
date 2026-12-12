package pl.piomin.services.myaward.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.stringResource
import pl.piomin.services.myaward.shared.resources.Res
import pl.piomin.services.myaward.shared.resources.failure_heading
import pl.piomin.services.myaward.shared.resources.failure_retry
import pl.piomin.services.myaward.shared.resources.signin_busy
import pl.piomin.services.myaward.shared.resources.signin_button
import pl.piomin.services.myaward.shared.resources.signin_heading
import pl.piomin.services.myaward.shared.resources.signin_purpose
import pl.piomin.services.myaward.shared.uimodel.SessionUiModel

/**
 * Sign-in: a heading, one sentence of purpose and a button that opens the system browser.
 * There is no text input here by design (D-04): credentials are typed only on the Keycloak page.
 */
@Composable
internal fun SignInScreen(
    model: SessionUiModel.Screen.SignIn,
    onSignIn: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.spacingMedium)) {
        ScreenHeading(stringResource(Res.string.signin_heading))
        Text(
            text = stringResource(Res.string.signin_purpose),
            style = MaterialTheme.typography.bodyLarge,
        )
        model.error?.let { error ->
            Text(
                text = error.text(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                // Announced when it appears, without moving focus.
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Button(
            onClick = onSignIn,
            enabled = !model.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minTouchTarget),
        ) {
            if (model.busy) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppDimensions.spacingSmall),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(AppDimensions.progressIndicatorSize),
                        strokeWidth = AppDimensions.progressStrokeWidth,
                    )
                    Text(stringResource(Res.string.signin_busy))
                }
            } else {
                Text(stringResource(Res.string.signin_button))
            }
        }
    }
}

/** A failed sign-in or profile load: one fixed localized message (never server text) and a retry. */
@Composable
internal fun FailureScreen(
    model: SessionUiModel.Screen.Failure,
    onRetry: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.spacingMedium)) {
        ScreenHeading(stringResource(Res.string.failure_heading))
        Text(
            text = model.message.text(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            // Announced when it appears, without moving focus.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minTouchTarget),
        ) {
            Text(stringResource(Res.string.failure_retry))
        }
    }
}
