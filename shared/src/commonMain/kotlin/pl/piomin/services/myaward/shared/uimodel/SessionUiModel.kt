package pl.piomin.services.myaward.shared.uimodel

import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.model.Me
import pl.piomin.services.myaward.shared.session.SessionState

/**
 * Names of the string resources the screens use. The enum keeps the state-to-screen mapping free
 * of Compose so it can be unit-tested; the `ui` package turns each entry into its resource.
 * [key] is the resource name in `composeResources/values/strings.xml`.
 */
enum class UiMessage(val key: String) {
    APP_NAME("app_name"),
    APP_NAME_CUSTOMER("app_name_customer"),
    APP_NAME_SHOPPER("app_name_shopper"),

    ROLE_ADMIN("role_admin"),
    ROLE_COMPANY("role_company"),
    ROLE_SHOPPER("role_shopper"),
    ROLE_CUSTOMER("role_customer"),

    AUDIENCE_ADMINISTRATORS("audience_administrators"),
    AUDIENCE_COMPANIES("audience_companies"),
    AUDIENCE_SHOPPERS("audience_shoppers"),
    AUDIENCE_CUSTOMERS("audience_customers"),

    FAILED_UNKNOWN("failed_unknown"),
    ;

    companion object {
        /** The role label of [role]. */
        fun roleLabel(role: Role): UiMessage =
            when (role) {
                Role.ADMIN -> ROLE_ADMIN
                Role.COMPANY -> ROLE_COMPANY
                Role.SHOPPER -> ROLE_SHOPPER
                Role.CUSTOMER -> ROLE_CUSTOMER
            }

        /** The audience an app that requires [role] is meant for ("This app is for Customers"). */
        fun audience(role: Role): UiMessage =
            when (role) {
                Role.ADMIN -> AUDIENCE_ADMINISTRATORS
                Role.COMPANY -> AUDIENCE_COMPANIES
                Role.SHOPPER -> AUDIENCE_SHOPPERS
                Role.CUSTOMER -> AUDIENCE_CUSTOMERS
            }

        /** The name of the app that requires [role]; the two mobile apps have their own names. */
        fun appName(role: Role): UiMessage =
            when (role) {
                Role.CUSTOMER -> APP_NAME_CUSTOMER
                Role.SHOPPER -> APP_NAME_SHOPPER
                Role.ADMIN, Role.COMPANY -> APP_NAME
            }
    }
}

/** What a screen shows, derived from the session state; pure, so every mapping is unit-tested. */
object SessionUiModel {
    /** Roles are always listed in this order, whatever order the server returned them in. */
    private val roleOrder = listOf(Role.ADMIN, Role.COMPANY, Role.SHOPPER, Role.CUSTOMER)

    sealed interface Screen {
        /** The sign-in screen; [busy] while the browser sign-in or the profile load runs. */
        data class SignIn(val busy: Boolean, val error: UiMessage?) : Screen

        /** The signed-in user as the server reports them; [email] is null when none is known. */
        data class Profile(
            val displayName: String,
            val email: String?,
            val roles: List<UiMessage>,
        ) : Screen
    }

    fun from(state: SessionState): Screen =
        when (state) {
            is SessionState.SignedOut -> Screen.SignIn(busy = false, error = null)
            is SessionState.SigningIn -> Screen.SignIn(busy = true, error = null)
            is SessionState.SignedIn -> profile(state.me)
            // Interim until the refused and failure screens exist (plan 01-15 task 2).
            is SessionState.Refused -> Screen.SignIn(busy = false, error = UiMessage.FAILED_UNKNOWN)
            is SessionState.Failed -> Screen.SignIn(busy = false, error = UiMessage.FAILED_UNKNOWN)
        }

    private fun profile(me: Me): Screen.Profile =
        Screen.Profile(
            displayName = me.displayName,
            email = me.email,
            roles = roleOrder.filter { it in me.roles }.map(UiMessage::roleLabel),
        )
}
