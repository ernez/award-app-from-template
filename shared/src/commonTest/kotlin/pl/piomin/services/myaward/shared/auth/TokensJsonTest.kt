package pl.piomin.services.myaward.shared.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class TokensJsonTest {
    @Test
    fun `a full token set round trips`() {
        val tokens = Tokens("access-value", "id-value", 1_700_000_000, "refresh-value")

        assertEquals(tokens, TokensJson.decode(TokensJson.encode(tokens)))
    }

    @Test
    fun `a null id token and a null refresh token round trip`() {
        val tokens = Tokens("access-value", null, 42)

        assertEquals(tokens, TokensJson.decode(TokensJson.encode(tokens)))
    }

    @Test
    fun `blank input reads as no tokens`() {
        assertNull(TokensJson.decode(""))
        assertNull(TokensJson.decode("   \n"))
    }

    @Test
    fun `input that is not JSON reads as no tokens`() {
        assertNull(TokensJson.decode("not json at all"))
        assertNull(TokensJson.decode("[1,2,3]"))
        assertNull(TokensJson.decode("""{"accessToken":"""))
    }

    @Test
    fun `JSON missing the access token reads as no tokens`() {
        assertNull(TokensJson.decode("""{"idToken":"x","expiresAtEpochSeconds":1}"""))
    }

    @Test
    fun `a blank access token reads as no tokens`() {
        assertNull(TokensJson.decode("""{"accessToken":"  ","expiresAtEpochSeconds":1}"""))
    }

    @Test
    fun `a wrongly typed field reads as no tokens`() {
        assertNull(TokensJson.decode("""{"accessToken":123}"""))
    }

    @Test
    fun `unknown fields written by a newer version are ignored`() {
        val decoded = TokensJson.decode("""{"accessToken":"a","expiresAtEpochSeconds":5,"future":true}""")

        assertEquals(Tokens("a", null, 5), decoded)
    }

    @Test
    fun `tokens redact every secret in toString`() {
        val text = Tokens("access-value", "id-value", 7, "refresh-value").toString()

        assertFalse(text.contains("access-value"))
        assertFalse(text.contains("id-value"))
        assertFalse(text.contains("refresh-value"))
        assertEquals("Tokens(expiresAtEpochSeconds=7, <redacted>)", text)
    }
}
