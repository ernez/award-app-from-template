package pl.piomin.services.myaward.shared.uimodel

import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.model.Me
import pl.piomin.services.myaward.shared.session.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionUiModelTest {
    private fun me(
        name: String = "Ana Test",
        email: String? = "ana@example.test",
        vararg roles: Role,
    ) = Me(subject = "sub-1", displayName = name, email = email, roles = roles.toSet())

    // ---- sign-in states ----

    @Test
    fun signedOutShowsIdleSignIn() {
        assertEquals(
            SessionUiModel.Screen.SignIn(busy = false, error = null),
            SessionUiModel.from(SessionState.SignedOut),
        )
    }

    @Test
    fun signingInShowsBusySignIn() {
        assertEquals(
            SessionUiModel.Screen.SignIn(busy = true, error = null),
            SessionUiModel.from(SessionState.SigningIn),
        )
    }

    // ---- profile ----

    @Test
    fun signedInShowsServerNameAndEmail() {
        val screen = SessionUiModel.from(SessionState.SignedIn(me("Ana Test", "ana@example.test", Role.CUSTOMER)))

        val profile = assertIs<SessionUiModel.Screen.Profile>(screen)
        assertEquals("Ana Test", profile.displayName)
        assertEquals("ana@example.test", profile.email)
        assertEquals(listOf(UiMessage.ROLE_CUSTOMER), profile.roles)
    }

    @Test
    fun displayNameComesFromTheMeValueNotFromAnyOtherSource() {
        val first = SessionUiModel.from(SessionState.SignedIn(me("First Name", null, Role.SHOPPER)))
        val second = SessionUiModel.from(SessionState.SignedIn(me("Second Name", null, Role.SHOPPER)))

        assertEquals("First Name", assertIs<SessionUiModel.Screen.Profile>(first).displayName)
        assertEquals("Second Name", assertIs<SessionUiModel.Screen.Profile>(second).displayName)
    }

    @Test
    fun rolesAreListedInTheFixedOrderWhateverTheInputOrder() {
        val state = SessionState.SignedIn(me("Ana Test", "a@example.test", Role.CUSTOMER, Role.ADMIN, Role.SHOPPER, Role.COMPANY))

        val profile = assertIs<SessionUiModel.Screen.Profile>(SessionUiModel.from(state))

        assertEquals(
            listOf(UiMessage.ROLE_ADMIN, UiMessage.ROLE_COMPANY, UiMessage.ROLE_SHOPPER, UiMessage.ROLE_CUSTOMER),
            profile.roles,
        )
    }

    @Test
    fun twoRolesAreShownInTheFixedOrder() {
        val profile =
            assertIs<SessionUiModel.Screen.Profile>(
                SessionUiModel.from(SessionState.SignedIn(me("Ana Test", "a@example.test", Role.CUSTOMER, Role.SHOPPER))),
            )

        assertEquals(listOf(UiMessage.ROLE_SHOPPER, UiMessage.ROLE_CUSTOMER), profile.roles)
    }

    @Test
    fun signedInWithoutEmailGivesNullEmail() {
        val profile =
            assertIs<SessionUiModel.Screen.Profile>(
                SessionUiModel.from(SessionState.SignedIn(me("Ana Test", null, Role.CUSTOMER))),
            )

        assertNull(profile.email)
    }

    @Test
    fun signedInWithNoKnownRoleListsNoRoleAndDoesNotCrash() {
        val profile = assertIs<SessionUiModel.Screen.Profile>(SessionUiModel.from(SessionState.SignedIn(me("Ana Test", null))))

        assertTrue(profile.roles.isEmpty())
    }

    // ---- message helpers ----

    @Test
    fun everyRoleHasItsOwnLabelAudienceAndAppName() {
        assertEquals(
            Role.entries.size,
            Role.entries.map(UiMessage::roleLabel).toSet().size,
        )
        assertEquals(UiMessage.AUDIENCE_CUSTOMERS, UiMessage.audience(Role.CUSTOMER))
        assertEquals(UiMessage.AUDIENCE_SHOPPERS, UiMessage.audience(Role.SHOPPER))
        assertEquals(UiMessage.APP_NAME_CUSTOMER, UiMessage.appName(Role.CUSTOMER))
        assertEquals(UiMessage.APP_NAME_SHOPPER, UiMessage.appName(Role.SHOPPER))
        assertEquals(UiMessage.APP_NAME, UiMessage.appName(Role.ADMIN))
    }

    @Test
    fun messageKeysAreUniqueSnakeCaseResourceNames() {
        val keys = UiMessage.entries.map { it.key }

        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.all { key -> key.isNotEmpty() && key.all { it in 'a'..'z' || it == '_' } })
    }
}
