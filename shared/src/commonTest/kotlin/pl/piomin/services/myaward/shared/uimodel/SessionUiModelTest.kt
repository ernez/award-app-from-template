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

    // ---- failures: chosen from the stable code only ----

    private fun failureOf(code: String): UiMessage =
        assertIs<SessionUiModel.Screen.Failure>(SessionUiModel.from(SessionState.Failed(code))).message

    @Test
    fun eachKnownFailureCodeGivesItsMessage() {
        assertEquals(UiMessage.FAILED_NETWORK, failureOf("network"))
        assertEquals(UiMessage.FAILED_UNAUTHORIZED, failureOf("unauthorized"))
        assertEquals(UiMessage.FAILED_FORBIDDEN, failureOf("forbidden"))
        assertEquals(UiMessage.FAILED_MALFORMED, failureOf("malformed"))
        assertEquals(UiMessage.FAILED_UNKNOWN, failureOf("unknown"))
    }

    @Test
    fun codesTheViewModelEmitsWithoutADedicatedMessageMapToTheGenericOne() {
        // The session layer also emits these stable codes; they have no message of their own.
        listOf("server", "access_denied", "invalid_response").forEach { code ->
            assertEquals(UiMessage.FAILED_UNKNOWN, failureOf(code), code)
        }
    }

    @Test
    fun anUnknownEmptyOrServerLikeCodeGivesTheGenericMessageAndIsNeverEchoed() {
        val serverLike = "java.net.ConnectException: Connection refused to 10.0.0.5:8080 <script>alert(1)</script>"

        listOf("", " ", "NETWORK", "Network", "network ", "totally-new-code", serverLike).forEach { code ->
            val screen = SessionUiModel.from(SessionState.Failed(code))

            val failure = assertIs<SessionUiModel.Screen.Failure>(screen)
            assertEquals(UiMessage.FAILED_UNKNOWN, failure.message, "code <$code>")
            // The screen model holds a message key only, so no part of the code can reach the UI text.
            assertEquals(SessionUiModel.Screen.Failure(UiMessage.FAILED_UNKNOWN), screen)
        }
    }

    // ---- refused: audience of the app and the role labels, never profile data ----

    @Test
    fun refusedNamesTheCustomerAudienceAndListsTheShopperRole() {
        val screen = SessionUiModel.from(SessionState.Refused(Role.CUSTOMER, setOf(Role.SHOPPER)))

        assertEquals(
            SessionUiModel.Screen.Refused(
                audience = UiMessage.AUDIENCE_CUSTOMERS,
                actualRoles = listOf(UiMessage.ROLE_SHOPPER),
            ),
            screen,
        )
    }

    @Test
    fun refusedInTheShopperAppNamesTheShopperAudience() {
        val screen =
            assertIs<SessionUiModel.Screen.Refused>(
                SessionUiModel.from(SessionState.Refused(Role.SHOPPER, setOf(Role.CUSTOMER, Role.ADMIN))),
            )

        assertEquals(UiMessage.AUDIENCE_SHOPPERS, screen.audience)
        assertEquals(listOf(UiMessage.ROLE_ADMIN, UiMessage.ROLE_CUSTOMER), screen.actualRoles)
    }

    @Test
    fun refusedWithNoRolesListsNoRolesAndDoesNotCrash() {
        val screen = assertIs<SessionUiModel.Screen.Refused>(SessionUiModel.from(SessionState.Refused(Role.CUSTOMER, emptySet())))

        assertEquals(UiMessage.AUDIENCE_CUSTOMERS, screen.audience)
        assertTrue(screen.actualRoles.isEmpty())
    }

    @Test
    fun refusedIsNotAProfileAndCarriesNoPersonalData() {
        val screen = SessionUiModel.from(SessionState.Refused(Role.CUSTOMER, setOf(Role.SHOPPER)))

        assertTrue(screen !is SessionUiModel.Screen.Profile)
        // The model has only message keys: no name, no email, no subject.
        assertTrue(screen.toString().none { it == '@' })
        assertEquals(
            screen,
            SessionUiModel.from(SessionState.Refused(Role.CUSTOMER, setOf(Role.SHOPPER))),
        )
    }

    @Test
    fun failedAndRefusedNoLongerShowTheSignInScreen() {
        assertTrue(SessionUiModel.from(SessionState.Failed("network")) !is SessionUiModel.Screen.SignIn)
        assertTrue(SessionUiModel.from(SessionState.Refused(Role.CUSTOMER, emptySet())) !is SessionUiModel.Screen.SignIn)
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
