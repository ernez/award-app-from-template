package pl.piomin.services.myaward.shared.session

import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.URLBuilder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.EndSessionFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import org.publicvalue.multiplatform.oidc.types.remote.AccessTokenResponse
import pl.piomin.services.myaward.shared.api.ApiResult
import pl.piomin.services.myaward.shared.auth.AuthConfig
import pl.piomin.services.myaward.shared.auth.OidcAuthClient
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.auth.RoleGate
import pl.piomin.services.myaward.shared.auth.Tokens
import pl.piomin.services.myaward.shared.auth.jwtWithRoles
import pl.piomin.services.myaward.shared.fakes.FakeMeRepository
import pl.piomin.services.myaward.shared.fakes.FakeTokenStore
import pl.piomin.services.myaward.shared.model.Me
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * [SessionViewModel] together with the real [OidcAuthClient] (WR-01): the end-session request of a
 * restored session must carry the stored ID token, although the view model wipes the store first.
 * Only the browser part ([CodeAuthFlowFactory]) is faked.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionSignOutWithOidcClientTest {
    private val config =
        AuthConfig(
            issuer = "https://issuer.test/realms/myaward",
            clientId = "myaward-customer",
            redirectUri = "pl.example.customer://oauth/callback",
            requiredRole = Role.CUSTOMER,
        )

    private class RecordingFlows : CodeAuthFlowFactory {
        val endSessionIdTokens = mutableListOf<String?>()

        override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow =
            object : CodeAuthFlow {
                override suspend fun getAccessToken(
                    configureAuthUrl: (URLBuilder.() -> Unit)?,
                    configureTokenExchange: (HttpRequestBuilder.() -> Unit)?,
                ): AccessTokenResponse = error("unused")

                override suspend fun startLogin(configureAuthUrl: (URLBuilder.() -> Unit)?): AuthCodeRequest = error("unused")

                override suspend fun canContinueLogin(): Boolean = false

                override suspend fun continueLogin(configureTokenExchange: (HttpRequestBuilder.() -> Unit)?): AccessTokenResponse =
                    error("unused")
            }

        override fun createEndSessionFlow(client: OpenIdConnectClient): EndSessionFlow =
            object : EndSessionFlow {
                override suspend fun endSession(
                    idToken: String?,
                    configureEndSessionUrl: (URLBuilder.() -> Unit)?,
                ) {
                    endSessionIdTokens += idToken
                }

                override suspend fun startLogout(
                    idToken: String?,
                    configureEndSessionUrl: (URLBuilder.() -> Unit)?,
                ) = error("unused")

                override suspend fun canContinueLogout(): Boolean = false

                override suspend fun continueLogout() = error("unused")
            }
    }

    private class Rig(
        val flows: RecordingFlows,
        val store: FakeTokenStore,
        val vm: SessionViewModel,
    )

    private fun TestScope.rig(stored: Tokens?): Rig {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeTokenStore(stored)
        val flows = RecordingFlows()
        val auth = OidcAuthClient(config, flows, store, dispatcher)
        val me = FakeMeRepository(ApiResult.Success(Me("sub", "Name", null, setOf(Role.CUSTOMER))))
        return Rig(flows, store, SessionViewModel(auth, store, me, RoleGate(Role.CUSTOMER), dispatcher))
    }

    @Test
    fun `restore then sign-out sends the stored id token as id_token_hint and wipes the store`() = runTest {
        val r = rig(Tokens(jwtWithRoles("customer"), "stored-id-token", 0, "refresh"))
        r.vm.restore()
        advanceUntilIdle()
        assertIs<SessionState.SignedIn>(r.vm.state.value)

        r.vm.signOut()
        advanceUntilIdle()

        assertEquals(SessionState.SignedOut, r.vm.state.value)
        assertNull(r.store.load())
        assertEquals(listOf<String?>("stored-id-token"), r.flows.endSessionIdTokens)
    }

    @Test
    fun `sign-out of a session without a stored id token ends the remote session without a hint`() = runTest {
        val r = rig(Tokens(jwtWithRoles("customer"), null, 0, "refresh"))
        r.vm.restore()
        advanceUntilIdle()

        r.vm.signOut()
        advanceUntilIdle()

        assertNull(r.store.load())
        assertEquals(listOf<String?>(null), r.flows.endSessionIdTokens)
    }
}
