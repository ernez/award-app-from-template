package pl.piomin.services.myaward.shared.auth

import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import org.publicvalue.multiplatform.oidc.DefaultOpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectClientConfig
import org.publicvalue.multiplatform.oidc.OpenIdConnectException
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.types.CodeChallengeMethod
import org.publicvalue.multiplatform.oidc.types.remote.AccessTokenResponse
import org.publicvalue.multiplatform.oidc.types.remote.ErrorResponse
import kotlin.concurrent.Volatile

/**
 * [AuthClient] over kmp-oidc: Authorization Code with PKCE (S256) through the system browser,
 * refresh with the stored refresh token, and end of the identity-provider session.
 *
 * The platform part of the browser round trip (Custom Tabs on Android, the web authentication
 * session on iOS) is the [flowFactory], supplied by each app, so this class stays in common code.
 * Issuer, client id and redirect URI come only from [config].
 *
 * The library does not verify the ID token signature on the device; the server validates every
 * access token (D-02, research Pattern 6). A fresh library client is built per operation, so no
 * discovery state outlives the call.
 *
 * Nothing is logged: tokens, authorization codes and the redirect URL never leave this class except
 * inside [AuthOutcome.Success]. Failures map to the stable codes `network`, `invalid_response`,
 * `access_denied` and `unknown`; a refresh that cannot read the token store returns
 * `store_unavailable`, which the bearer layer treats like `network` (the session is kept).
 */
class OidcAuthClient(
    private val config: AuthConfig,
    private val flowFactory: CodeAuthFlowFactory,
    private val tokenStore: TokenStore,
    private val dispatcher: CoroutineDispatcher,
    private val httpClient: HttpClient = DefaultOpenIdConnectClient.DefaultHttpClient,
) : AuthClient {
    // Kept in memory so a sign-out right after sign-in can send id_token_hint even though the
    // session layer clears the token store first (and a refused sign-in never reaches the store).
    // After an app restart it is empty; the session layer then passes the stored token as the hint.
    @Volatile
    private var sessionIdToken: String? = null

    override suspend fun signIn(): AuthOutcome =
        guarded {
            val response = flowFactory.createAuthFlow(newClient()).getAccessToken()
            val tokens = response.toTokens(previous = null)
            sessionIdToken = tokens.idToken
            AuthOutcome.Success(tokens)
        }

    override suspend fun refresh(): AuthOutcome =
        withContext(dispatcher) {
            guarded {
                // A store that cannot be read right now (a locked or briefly unavailable secure store) says
                // nothing about the session: report it as unavailable, never as a rejected session, so the
                // caller keeps the stored tokens and retries later instead of signing the user out.
                val stored =
                    try {
                        tokenStore.load()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        return@guarded AuthOutcome.Failed(CODE_STORE_UNAVAILABLE)
                    }
                // Without a refresh token the session cannot continue: the user must sign in again.
                val refreshToken = stored?.refreshToken ?: return@guarded AuthOutcome.Failed(CODE_ACCESS_DENIED)
                val response = newClient().refreshToken(refreshToken)
                val tokens = response.toTokens(previous = stored)
                sessionIdToken = tokens.idToken ?: sessionIdToken
                AuthOutcome.Success(tokens)
            }
        }

    override suspend fun signOut(idTokenHint: String?) {
        // The caller's hint wins: after an app restart the in-memory copy is empty and the session
        // layer has already wiped the store, so the hint is the only place the token survives.
        val idToken = idTokenHint ?: sessionIdToken ?: storedIdTokenOrNull()
        sessionIdToken = null
        try {
            flowFactory.createEndSessionFlow(newClient()).endSession(idToken)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Closing the browser or an unreachable provider must not block the local sign-out.
        }
    }

    private suspend fun storedIdTokenOrNull(): String? =
        try {
            tokenStore.load()?.idToken
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private fun newClient(): OpenIdConnectClient =
        DefaultOpenIdConnectClient(
            httpClient = httpClient,
            config =
                OpenIdConnectClientConfig(discoveryUri = config.issuer.trimEnd('/') + DISCOVERY_PATH).apply {
                    clientId = config.clientId
                    redirectUri = config.redirectUri
                    postLogoutRedirectUri = config.postLogoutRedirectUri
                    scope = config.scopes.joinToString(" ")
                    codeChallengeMethod = CodeChallengeMethod.S256
                },
        )

    private suspend fun guarded(block: suspend () -> AuthOutcome): AuthOutcome =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: OpenIdConnectException.AuthenticationCancelled) {
            AuthOutcome.Cancelled
        } catch (e: OpenIdConnectException) {
            AuthOutcome.Failed(e.toCode())
        } catch (_: IOException) {
            AuthOutcome.Failed(CODE_NETWORK)
        } catch (_: Exception) {
            AuthOutcome.Failed(CODE_UNKNOWN)
        }

    private fun OpenIdConnectException.toCode(): String =
        when (this) {
            is OpenIdConnectException.AuthenticationFailure ->
                if (message.contains(ACCESS_DENIED)) CODE_ACCESS_DENIED else CODE_INVALID_RESPONSE
            is OpenIdConnectException.UnsuccessfulTokenRequest -> tokenRequestCode()
            is OpenIdConnectException.DiscoveryFailure -> CODE_NETWORK
            is OpenIdConnectException.TechnicalFailure ->
                if (generateSequence<Throwable>(this) { it.cause }.any { it is IOException }) CODE_NETWORK else CODE_UNKNOWN
            is OpenIdConnectException.InvalidConfiguration -> CODE_UNKNOWN
            else -> CODE_INVALID_RESPONSE
        }

    private fun OpenIdConnectException.UnsuccessfulTokenRequest.tokenRequestCode(): String =
        when {
            // A provider-side outage is transient: it must not end a session that may still be valid.
            statusCode.value >= SERVER_ERROR_STATUS -> CODE_NETWORK
            errorResponse?.error in REJECTING_ERRORS -> CODE_ACCESS_DENIED
            else -> CODE_INVALID_RESPONSE
        }

    private fun AccessTokenResponse.toTokens(previous: Tokens?): Tokens =
        Tokens(
            accessToken = access_token,
            idToken = id_token ?: previous?.idToken,
            expiresAtEpochSeconds = received_at + (expires_in ?: 0),
            refreshToken = refresh_token ?: previous?.refreshToken,
        )

    private companion object {
        const val DISCOVERY_PATH = "/.well-known/openid-configuration"
        const val SERVER_ERROR_STATUS = 500
        const val ACCESS_DENIED = "access_denied"
        const val CODE_NETWORK = "network"
        const val CODE_INVALID_RESPONSE = "invalid_response"
        const val CODE_ACCESS_DENIED = "access_denied"
        const val CODE_UNKNOWN = "unknown"

        // Same literal as REFRESH_FAILED_STORE_UNAVAILABLE in BearerAuth.kt, which treats it as retryable.
        const val CODE_STORE_UNAVAILABLE = "store_unavailable"

        val REJECTING_ERRORS =
            setOf(
                ErrorResponse.Error.invalid_grant,
                ErrorResponse.Error.invalid_client,
                ErrorResponse.Error.unauthorized_client,
                ErrorResponse.Error.access_denied,
            )
    }
}
