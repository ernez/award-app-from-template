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
import pl.piomin.services.myaward.shared.resources.refused_heading
import pl.piomin.services.myaward.shared.resources.refused_message
import pl.piomin.services.myaward.shared.resources.refused_roles_label
import pl.piomin.services.myaward.shared.resources.refused_try_another
import pl.piomin.services.myaward.shared.uimodel.SessionUiModel

/**
 * The account signed in but has another role. Names the audience of this app and the role labels
 * of the account, and offers a fresh sign-in; it shows no profile data of the refused account.
 */
@Composable
internal fun RefusedScreen(
    model: SessionUiModel.Screen.Refused,
    onTryAnother: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.spacingMedium)) {
        ScreenHeading(stringResource(Res.string.refused_heading))
        Text(
            text = stringResource(Res.string.refused_message, model.audience.text()),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (model.actualRoles.isNotEmpty()) {
            Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    text = stringResource(Res.string.refused_roles_label),
                    style = MaterialTheme.typography.labelMedium,
                )
                model.actualRoles.forEach { role ->
                    Text(text = role.text(), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Button(
            onClick = onTryAnother,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minTouchTarget),
        ) {
            Text(stringResource(Res.string.refused_try_another))
        }
    }
}
