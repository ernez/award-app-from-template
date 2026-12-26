package pl.piomin.services.myaward.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.stringResource
import pl.piomin.services.myaward.shared.resources.Res
import pl.piomin.services.myaward.shared.resources.profile_email_label
import pl.piomin.services.myaward.shared.resources.profile_heading
import pl.piomin.services.myaward.shared.resources.profile_name_label
import pl.piomin.services.myaward.shared.resources.profile_roles_label
import pl.piomin.services.myaward.shared.resources.profile_signout
import pl.piomin.services.myaward.shared.uimodel.SessionUiModel

/**
 * The signed-in user as the server reports them: name, email when known, and the role labels.
 * [signedInSlot] is the app's own content for a signed-in user, shown below the details.
 */
@Composable
internal fun ProfileScreen(
    model: SessionUiModel.Screen.Profile,
    onSignOut: () -> Unit,
    signedInSlot: @Composable () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.spacingMedium)) {
        ScreenHeading(stringResource(Res.string.profile_heading))
        LabelledValue(label = stringResource(Res.string.profile_name_label), values = listOf(model.displayName))
        model.email?.let { email ->
            LabelledValue(label = stringResource(Res.string.profile_email_label), values = listOf(email))
        }
        if (model.roles.isNotEmpty()) {
            LabelledValue(
                label = stringResource(Res.string.profile_roles_label),
                values = model.roles.map { it.text() },
            )
        }
        signedInSlot()
        Button(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minTouchTarget),
        ) {
            Text(stringResource(Res.string.profile_signout))
        }
    }
}

/** A small caption with its value(s), read by screen readers as one item. */
@Composable
private fun LabelledValue(
    label: String,
    values: List<String>,
) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = MaterialTheme.typography.labelMedium)
        values.forEach { value ->
            Text(text = value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
