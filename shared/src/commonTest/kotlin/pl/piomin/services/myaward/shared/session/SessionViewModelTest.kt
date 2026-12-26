package pl.piomin.services.myaward.shared.session

import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import pl.piomin.services.myaward.shared.api.ApiError
import pl.piomin.services.myaward.shared.api.ApiResult
import pl.piomin.services.myaward.shared.auth.AuthClient
import pl.piomin.services.myaward.shared.auth.AuthOutcome
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.auth.RoleGate
import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.auth.Tokens
import pl.piomin.services.myaward.shared.auth.jwtWithRoles
import pl.piomin.services.myaward.shared.auth.unsignedJwt
import pl.piomin.services.myaward.shared.fakes.FakeAuthClient
import pl.piomin.services.myaward.shared.fakes.FakeMeRepository
import pl.piomin.services.myaward.shared.fakes.FakeTokenStore
import pl.piomin.services.myaward.shared.model.Me
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {
    private val serverMe = Me("sub-1", "Server Name", "a@example.test", setOf(Role.CUSTOMER))

    private fun tokensFor(vararg roles: String) = Tokens(jwtWithRoles(*roles), null, 0)

    private class Rig(
        val auth: FakeAuthClient,
        val store: TokenStore,
        val me: FakeMeRepository,
        val vm: SessionViewModel,
    )

    private fun TestScope.rig(
        required: Role = Role.CUSTOMER,
        auth: FakeAuthClient = FakeAuthClient(),
        store: TokenStore = FakeTokenStore(),
        me: FakeMeRepository = FakeMeRepository(ApiResult.Success(serverMe)),
        authOverride: AuthClient? = null,
        sessionEnded: Flow<Unit> = emptyFlow(),
    ): Rig {
        val vm =
            SessionViewModel(
                authOverride ?: auth,
                store,
                me,
                RoleGate(required),
                StandardTestDispatcher(testScheduler),
                sessionEnded,
            )
        return Rig(auth, store, me, vm)
    }

    private fun TestScope.settled(rig: Rig, action: SessionViewModel.() -> Unit): SessionState {
        rig.vm.action()
        advanceUntilIdle()
        return rig.vm.state.value
    }

    // ---- sign-in ----

    @Test
    fun `sign-in as the required role passes through SigningIn to SignedIn with the server profile`() = runTest {
        val tokens = tokensFor("customer")
        val r = rig(auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Success(tokens))))

        r.vm.state.test {
            assertEquals(SessionState.SignedOut, awaitItem())
            r.vm.signIn()
            assertEquals(SessionState.SigningIn, awaitItem())
            assertEquals(SessionState.SignedIn(serverMe), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(tokens, r.store.load())
        assertEquals(1, r.me.calls)
        assertEquals(0, r.auth.signOutCalls)
    }

    @Test
    fun `the profile comes from the server and not from a claim in the token`() = runTest {
        val token = unsignedJwt("""{"name":"Token Name","realm_access":{"roles":["customer"]}}""")
        val r = rig(auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Success(Tokens(token, null, 0)))))

        val state = settled(r) { signIn() }

        val signedIn = state as SessionState.SignedIn
        assertEquals("Server Name", signedIn.me.displayName)
    }

    @Test
    fun `wrong-role and unreadable tokens end in Refused with an empty store and one remote sign-out`() = runTest {
        val cases = listOf(
            Triple(Role.CUSTOMER, jwtWithRoles("shopper"), setOf(Role.SHOPPER)),
            Triple(Role.SHOPPER, jwtWithRoles("customer"), setOf(Role.CUSTOMER)),
            Triple(Role.CUSTOMER, unsignedJwt("""{"sub":"s"}"""), emptySet()),
            Triple(Role.SHOPPER, "not-a-jwt", emptySet()),
        )
        for ((required, token, actual) in cases) {
            val store = FakeTokenStore(Tokens("stale", null, 0))
            val r = rig(
                required = required,
                auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Success(Tokens(token, null, 0)))),
                store = store,
            )

            val state = settled(r) { signIn() }

            assertEquals(SessionState.Refused(required, actual), state, "required=$required")
            assertNull(store.load(), "store must be empty for required=$required")
            assertEquals(1, r.auth.signOutCalls, "one remote sign-out for required=$required")
            assertEquals(0, r.me.calls, "profile must not be loaded for required=$required")
        }
    }

    @Test
    fun `a cancelled browser sign-in returns to SignedOut`() = runTest {
        val r = rig(auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Cancelled)))

        assertEquals(SessionState.SignedOut, settled(r) { signIn() })
        assertNull(r.store.load())
        assertEquals(0, r.me.calls)
    }

    @Test
    fun `a failed sign-in surfaces the stable code`() = runTest {
        val r = rig(auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Failed("access_denied"))))

        assertEquals(SessionState.Failed("access_denied"), settled(r) { signIn() })
        assertNull(r.store.load())
    }

    @Test
    fun `an exception from the auth client ends in Failed unknown and not a stuck SigningIn`() = runTest {
        val throwing = object : AuthClient {
            override suspend fun signIn(): AuthOutcome = throw IllegalStateException("boom")

            override suspend fun refresh(): AuthOutcome = AuthOutcome.Cancelled

            override suspend fun signOut(idTokenHint: String?) = Unit
        }
        val r = rig(authOverride = throwing)

        assertEquals(SessionState.Failed("unknown"), settled(r) { signIn() })
    }

    @Test
    fun `a failing token store ends in Failed unknown`() = runTest {
        val broken = object : TokenStore {
            override suspend fun load(): Tokens? = null

            override suspend fun save(tokens: Tokens) = throw IllegalStateException("keystore")

            override suspend fun clear() = Unit
        }
        val r = rig(
            auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Success(tokensFor("customer")))),
            store = broken,
        )

        assertEquals(SessionState.Failed("unknown"), settled(r) { signIn() })
    }

    @Test
    fun `a second sign-in while one is running is ignored`() = runTest {
        val release = CompletableDeferred<AuthOutcome>()
        val slow = object : AuthClient {
            var calls = 0

            override suspend fun signIn(): AuthOutcome {
                calls++
                return release.await()
            }

            override suspend fun refresh(): AuthOutcome = AuthOutcome.Cancelled

            override suspend fun signOut(idTokenHint: String?) = Unit
        }
        val r = rig(authOverride = slow)

        r.vm.signIn()
        advanceUntilIdle()
        r.vm.signIn()
        advanceUntilIdle()
        assertEquals(1, slow.calls)

        release.complete(AuthOutcome.Cancelled)
        advanceUntilIdle()
        assertEquals(SessionState.SignedOut, r.vm.state.value)
    }

    // ---- profile load failures ----

    private fun TestScope.signInWith(result: ApiResult<Me>): Rig =
        rig(
            auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Success(tokensFor("customer")))),
            me = FakeMeRepository(result),
        )

    @Test
    fun `me returning 401 clears the session and fails with unauthorized`() = runTest {
        val r = signInWith(ApiResult.Failure(ApiError.Unauthorized("token.invalid")))

        assertEquals(SessionState.Failed("unauthorized"), settled(r) { signIn() })
        assertNull(r.store.load())
    }

    @Test
    fun `me returning 403 clears the session and fails with forbidden`() = runTest {
        val r = signInWith(ApiResult.Failure(ApiError.Forbidden()))

        assertEquals(SessionState.Failed("forbidden"), settled(r) { signIn() })
        assertNull(r.store.load())
    }

    @Test
    fun `a network failure keeps the tokens so a retry needs no browser`() = runTest {
        val r = signInWith(ApiResult.Failure(ApiError.Network))

        assertEquals(SessionState.Failed("network"), settled(r) { signIn() })
        assertEquals(tokensFor("customer"), r.store.load())
    }

    @Test
    fun `a malformed profile response fails with malformed`() = runTest {
        val r = signInWith(ApiResult.Failure(ApiError.Malformed))

        assertEquals(SessionState.Failed("malformed"), settled(r) { signIn() })
    }

    @Test
    fun `a server error fails with server and keeps the tokens`() = runTest {
        val r = signInWith(ApiResult.Failure(ApiError.Server(500, "internal")))

        assertEquals(SessionState.Failed("server"), settled(r) { signIn() })
        assertEquals(tokensFor("customer"), r.store.load())
    }

    // ---- restore ----

    @Test
    fun `restore with valid stored tokens signs in without opening the browser`() = runTest {
        val r = rig(store = FakeTokenStore(tokensFor("customer")))

        assertEquals(SessionState.SignedIn(serverMe), settled(r) { restore() })
        assertEquals(0, r.auth.signInCalls)
        assertEquals(0, r.auth.signOutCalls)
    }

    @Test
    fun `restore with no stored tokens is SignedOut`() = runTest {
        val r = rig()

        assertEquals(SessionState.SignedOut, settled(r) { restore() })
        assertEquals(0, r.me.calls)
    }

    @Test
    fun `restore clears stored tokens of the wrong role and gives SignedOut`() = runTest {
        val store = FakeTokenStore(tokensFor("shopper"))
        val r = rig(required = Role.CUSTOMER, store = store)

        assertEquals(SessionState.SignedOut, settled(r) { restore() })
        assertNull(store.load())
        assertEquals(0, r.me.calls)
        assertEquals(0, r.auth.signOutCalls)
    }

    @Test
    fun `restore clears unreadable stored tokens and gives SignedOut`() = runTest {
        val store = FakeTokenStore(Tokens("garbage", null, 0))
        val r = rig(store = store)

        assertEquals(SessionState.SignedOut, settled(r) { restore() })
        assertNull(store.load())
    }

    @Test
    fun `restore with a rejected stored session clears it`() = runTest {
        val store = FakeTokenStore(tokensFor("customer"))
        val r = rig(store = store, me = FakeMeRepository(ApiResult.Failure(ApiError.Unauthorized())))

        assertEquals(SessionState.Failed("unauthorized"), settled(r) { restore() })
        assertNull(store.load())
    }

    @Test
    fun `restore does not re-save the tokens it loaded`() = runTest {
        var saves = 0
        val inner = FakeTokenStore(tokensFor("customer"))
        val counting = object : TokenStore by inner {
            override suspend fun save(tokens: Tokens) {
                saves++
                inner.save(tokens)
            }
        }
        val r = rig(store = counting)

        settled(r) { restore() }

        assertEquals(0, saves)
    }

    // ---- sign-out ----

    @Test
    fun `sign-out clears the store and ends the remote session`() = runTest {
        val store = FakeTokenStore(tokensFor("customer"))
        val r = rig(store = store)
        settled(r) { restore() }

        assertEquals(SessionState.SignedOut, settled(r) { signOut() })
        assertNull(store.load())
        assertEquals(1, r.auth.signOutCalls)
    }

    @Test
    fun `sign-out after a restore passes the stored id token to the remote sign-out as the hint`() = runTest {
        val store = FakeTokenStore(Tokens(jwtWithRoles("customer"), "stored-id-token", 0))
        val r = rig(store = store)
        settled(r) { restore() }

        settled(r) { signOut() }

        assertNull(store.load(), "the local wipe still happens")
        assertEquals(listOf<String?>("stored-id-token"), r.auth.signOutHints)
    }

    @Test
    fun `sign-out with no stored id token sends no hint`() = runTest {
        val r = rig(store = FakeTokenStore(tokensFor("customer")))
        settled(r) { restore() }

        settled(r) { signOut() }

        assertEquals(listOf<String?>(null), r.auth.signOutHints)
    }

    @Test
    fun `sign-out still clears and ends the remote session when the store cannot be read`() = runTest {
        val unreadable = object : TokenStore {
            override suspend fun load(): Tokens? = throw IllegalStateException("keystore")

            override suspend fun save(tokens: Tokens) = Unit

            override suspend fun clear() = Unit
        }
        val r = rig(store = unreadable)

        assertEquals(SessionState.SignedOut, settled(r) { signOut() })
        assertEquals(listOf<String?>(null), r.auth.signOutHints)
    }

    @Test
    fun `a refused sign-in ends the remote session with the id token of that sign-in`() = runTest {
        val tokens = Tokens(jwtWithRoles("shopper"), "refused-id-token", 0)
        val r = rig(auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Success(tokens))))

        settled(r) { signIn() }

        assertEquals(listOf<String?>("refused-id-token"), r.auth.signOutHints)
    }

    @Test
    fun `sign-out clears the store even when the remote sign-out throws`() = runTest {
        val store = FakeTokenStore(tokensFor("customer"))
        val throwing = object : AuthClient {
            override suspend fun signIn(): AuthOutcome = AuthOutcome.Cancelled

            override suspend fun refresh(): AuthOutcome = AuthOutcome.Cancelled

            override suspend fun signOut(idTokenHint: String?) = throw IllegalStateException("offline")
        }
        val r = rig(store = store, authOverride = throwing)

        assertEquals(SessionState.SignedOut, settled(r) { signOut() })
        assertNull(store.load())
    }

    @Test
    fun `sign-out survives a failing store clear`() = runTest {
        val stubborn = object : TokenStore {
            override suspend fun load(): Tokens? = null

            override suspend fun save(tokens: Tokens) = Unit

            override suspend fun clear() = throw IllegalStateException("keystore")
        }
        val r = rig(store = stubborn)

        assertEquals(SessionState.SignedOut, settled(r) { signOut() })
        assertEquals(1, r.auth.signOutCalls)
    }

    // ---- the bearer client ended the session ----

    @Test
    fun `signedOut on a SignedIn session gives SignedOut and leaves the store and the provider alone`() = runTest {
        val store = FakeTokenStore(tokensFor("customer"))
        val r = rig(store = store)
        assertEquals(SessionState.SignedIn(serverMe), settled(r) { restore() })

        assertEquals(SessionState.SignedOut, settled(r) { signedOut() })
        // The bearer client has already cleared the tokens in real use; this call must not do it again.
        assertEquals(tokensFor("customer"), store.load())
        assertEquals(0, r.auth.signOutCalls)
    }

    @Test
    fun `signedOut leaves SignedOut and SigningIn and Failed and Refused exactly as they were`() = runTest {
        val idle = rig()
        assertEquals(SessionState.SignedOut, settled(idle) { signedOut() })

        val release = CompletableDeferred<AuthOutcome>()
        val slow = object : AuthClient {
            override suspend fun signIn(): AuthOutcome = release.await()

            override suspend fun refresh(): AuthOutcome = AuthOutcome.Cancelled

            override suspend fun signOut(idTokenHint: String?) = Unit
        }
        val running = rig(authOverride = slow)
        running.vm.signIn()
        advanceUntilIdle()
        assertEquals(SessionState.SigningIn, settled(running) { signedOut() })
        release.complete(AuthOutcome.Cancelled)
        advanceUntilIdle()

        val failed = rig(auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Failed("access_denied"))))
        settled(failed) { signIn() }
        assertEquals(SessionState.Failed("access_denied"), settled(failed) { signedOut() })

        val refused = rig(auth = FakeAuthClient(signInOutcomes = listOf(AuthOutcome.Success(tokensFor("shopper")))))
        val refusedState = settled(refused) { signIn() }
        assertEquals(refusedState, settled(refused) { signedOut() })
        assertEquals(SessionState.Refused(Role.CUSTOMER, setOf(Role.SHOPPER)), refusedState)
    }

    @Test
    fun `an event on the sessionEnded flow ends a SignedIn session like signedOut`() = runTest {
        val signal = SessionEndSignal()
        val r = rig(store = FakeTokenStore(tokensFor("customer")), sessionEnded = signal.events)
        assertEquals(SessionState.SignedIn(serverMe), settled(r) { restore() })

        signal.notifyEnded()
        advanceUntilIdle()

        assertEquals(SessionState.SignedOut, r.vm.state.value)
        assertEquals(0, r.auth.signOutCalls)
    }

    @Test
    fun `without an event the session stays SignedIn`() = runTest {
        val signal = SessionEndSignal()
        val r = rig(store = FakeTokenStore(tokensFor("customer")), sessionEnded = signal.events)

        assertEquals(SessionState.SignedIn(serverMe), settled(r) { restore() })
        advanceUntilIdle()

        assertEquals(SessionState.SignedIn(serverMe), r.vm.state.value)
    }

    @Test
    fun `an event raised before the view model exists does not end the session it later restores`() = runTest {
        val signal = SessionEndSignal()
        signal.notifyEnded()
        val r = rig(store = FakeTokenStore(tokensFor("customer")), sessionEnded = signal.events)

        assertEquals(SessionState.SignedIn(serverMe), settled(r) { restore() })
    }
}
