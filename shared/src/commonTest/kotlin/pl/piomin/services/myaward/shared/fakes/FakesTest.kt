package pl.piomin.services.myaward.shared.fakes

import kotlinx.coroutines.test.runTest
import pl.piomin.services.myaward.shared.auth.AuthOutcome
import pl.piomin.services.myaward.shared.auth.Tokens
import pl.piomin.services.myaward.shared.scanner.ScanResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class FakesTest {
    private val tokens = Tokens("access", "id", 1_000)

    @Test
    fun `token store round trips and clears`() = runTest {
        val store = FakeTokenStore()
        assertNull(store.load())

        store.save(tokens)
        assertEquals(tokens, store.load())

        store.clear()
        assertNull(store.load())
    }

    @Test
    fun `auth client replays the script and repeats the last outcome`() = runTest {
        val failed = AuthOutcome.Failed("network")
        val client = FakeAuthClient(
            signInOutcomes = listOf(AuthOutcome.Success(tokens), failed),
            refreshOutcomes = listOf(AuthOutcome.Cancelled),
        )

        assertEquals(AuthOutcome.Success(tokens), client.signIn())
        assertEquals(failed, client.signIn())
        assertEquals(failed, client.signIn())
        assertEquals(AuthOutcome.Cancelled, client.refresh())
        client.signOut()

        assertEquals(3, client.signInCalls)
        assertEquals(1, client.refreshCalls)
        assertEquals(1, client.signOutCalls)
    }

    @Test
    fun `scanner fake refuses to emit when no preview is showing`() {
        val scanner = FakeQrScanner()

        assertFalse(scanner.isShowing)
        assertFailsWith<IllegalStateException> { scanner.emit(ScanResult.PermissionDenied) }
    }

    @Test
    fun `tokens never print their values`() {
        val text = tokens.toString()

        assertFalse(text.contains("access"))
        assertFalse(text.contains("id,"))
        assertEquals("Tokens(expiresAtEpochSeconds=1000, <redacted>)", text)
    }
}
