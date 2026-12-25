package pl.piomin.services.myaward.shared.api

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import pl.piomin.services.myaward.shared.auth.AuthClient
import pl.piomin.services.myaward.shared.auth.AuthOutcome
import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.auth.Tokens

/** Stable failure code that [AuthClient.refresh] returns when only the network failed. */
internal const val REFRESH_FAILED_NETWORK = "network"

/**
 * Stable failure code that [AuthClient.refresh] returns when the token store could not be read (for
 * example a locked or briefly unavailable secure store). Says nothing about the session, so it is
 * retryable like [REFRESH_FAILED_NETWORK].
 */
internal const val REFRESH_FAILED_STORE_UNAVAILABLE = "store_unavailable"

/**
 * The access token was rejected (401) and the refresh could not be tried or finished because the
 * identity provider was unreachable, answered with a server error, or the token store could not be
 * read. The stored session is intact
 * and valid as far as anyone knows, so this is a retryable failure, not a sign-out. Carries no
 * token or server text.
 */
internal class RefreshUnavailableException : RuntimeException("Token refresh unavailable")

/**
 * Installs bearer authentication on an API client (through the `configure` hook of
 * [ApiClientFactory.create]).
 *
 * - The access token is read from [tokenStore] on every request, never cached in the client, so a
 *   sign-out is effective immediately. It is attached only to requests for the API origin of
 *   [apiBaseUrl].
 * - A 401 triggers exactly one refresh through [AuthClient.refresh] and one retry with the new
 *   token; the refreshed tokens are saved. A second 401 is returned as is: there is no refresh loop.
 * - When the refresh fails definitively (the refresh token is rejected or missing) the store is
 *   cleared and [onSignedOut] is called once; the 401 then surfaces as [ApiError.Unauthorized]. A
 *   failure that is only the network, or a token store that cannot be read right now, leaves the
 *   tokens alone, since the session may still be valid,
 *   and the call fails with [RefreshUnavailableException] instead of a 401, so callers can tell
 *   "retry later" ([ApiMeRepository] maps it to [ApiError.Network]) from "the session is over".
 * - With no stored tokens nothing is refreshed and nothing is signed out.
 *
 * No token is ever logged.
 */
fun HttpClientConfig<*>.installBearerAuth(
    apiBaseUrl: String,
    tokenStore: TokenStore,
    authClient: AuthClient,
    onSignedOut: suspend () -> Unit,
) {
    val apiOrigin = Url(apiBaseUrl)
    install(Auth) {
        bearer {
            cacheTokens = false
            loadTokens { tokenStore.load()?.toBearer() }
            sendWithoutRequest { request ->
                val target = request.url.build()
                target.host == apiOrigin.host && target.port == apiOrigin.port
            }
            refreshTokens {
                if (oldTokens == null) {
                    // Nothing was sent, so there is nothing to renew and nobody to sign out.
                    null
                } else {
                    when (val outcome = refreshOrNull(authClient)) {
                        is AuthOutcome.Success -> {
                            tokenStore.save(outcome.tokens)
                            outcome.tokens.toBearer()
                        }
                        is AuthOutcome.Failed ->
                            if (outcome.code == REFRESH_FAILED_NETWORK || outcome.code == REFRESH_FAILED_STORE_UNAVAILABLE) {
                                // Not null: that would hand the original 401 to the caller, which cannot be
                                // told apart from a rejected session and would end it.
                                throw RefreshUnavailableException()
                            } else {
                                signOutLocally(tokenStore, onSignedOut)
                            }
                        else -> signOutLocally(tokenStore, onSignedOut)
                    }
                }
            }
        }
    }
}

private suspend fun refreshOrNull(authClient: AuthClient): AuthOutcome =
    try {
        authClient.refresh()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        AuthOutcome.Failed("unknown")
    }

private suspend fun signOutLocally(
    tokenStore: TokenStore,
    onSignedOut: suspend () -> Unit,
): BearerTokens? {
    try {
        tokenStore.clear()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // The sign-out still has to be signalled even if the local store could not be wiped.
    }
    onSignedOut()
    return null
}

private fun Tokens.toBearer() = BearerTokens(accessToken, refreshToken)
