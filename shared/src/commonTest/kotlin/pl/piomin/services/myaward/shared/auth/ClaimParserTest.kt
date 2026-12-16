package pl.piomin.services.myaward.shared.auth

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Builds an unsigned three-part token around [payloadJson]; the parser never checks the signature. */
internal fun unsignedJwt(payloadJson: String, padded: Boolean = false): String {
    val option = if (padded) Base64.PaddingOption.PRESENT else Base64.PaddingOption.ABSENT
    val encoder = Base64.UrlSafe.withPadding(option)
    val header = encoder.encode("""{"alg":"none"}""".encodeToByteArray())
    val payload = encoder.encode(payloadJson.encodeToByteArray())
    return "$header.$payload.signature"
}

internal fun jwtWithRoles(vararg roles: String): String =
    unsignedJwt("""{"realm_access":{"roles":[${roles.joinToString(",") { "\"$it\"" }}]}}""")

class ClaimParserTest {
    private fun assertParsed(expected: Set<Role>, token: String) {
        val result = ClaimParser.parse(token)
        assertEquals(ClaimsResult.Parsed(expected), result)
    }

    private fun assertUnreadable(token: String) {
        val result = ClaimParser.parse(token)
        assertFalse(result is ClaimsResult.Parsed)
        assertIs<ClaimsResult.Unreadable>(result)
    }

    @Test
    fun `a single shopper role is read`() = assertParsed(setOf(Role.SHOPPER), jwtWithRoles("shopper"))

    @Test
    fun `admin and company are both read`() =
        assertParsed(setOf(Role.ADMIN, Role.COMPANY), jwtWithRoles("admin", "company"))

    @Test
    fun `all four known roles are read`() =
        assertParsed(Role.entries.toSet(), jwtWithRoles("admin", "company", "shopper", "customer"))

    @Test
    fun `unknown role names are dropped`() =
        assertParsed(setOf(Role.SHOPPER), jwtWithRoles("shopper", "superuser", "offline_access", "SHOPPER"))

    @Test
    fun `a token without realm_access is parsed with no roles`() =
        assertParsed(emptySet(), unsignedJwt("""{"sub":"s-1"}"""))

    @Test
    fun `realm_access that is not an object gives no roles`() =
        assertParsed(emptySet(), unsignedJwt("""{"realm_access":"shopper"}"""))

    @Test
    fun `realm_access without roles gives no roles`() =
        assertParsed(emptySet(), unsignedJwt("""{"realm_access":{}}"""))

    @Test
    fun `roles that is not a list gives no roles`() =
        assertParsed(emptySet(), unsignedJwt("""{"realm_access":{"roles":"shopper"}}"""))

    @Test
    fun `numbers nulls and objects in the list are skipped but valid strings are kept`() =
        assertParsed(
            setOf(Role.SHOPPER, Role.CUSTOMER),
            unsignedJwt("""{"realm_access":{"roles":["shopper",5,null,{"a":1},true,"customer"]}}"""),
        )

    @Test
    fun `padded and unpadded Base64URL payloads both decode`() {
        val json = """{"realm_access":{"roles":["shopper"]}}"""
        val padded = unsignedJwt(json, padded = true)
        val unpadded = unsignedJwt(json, padded = false)

        assertTrue(padded.split(".")[1].endsWith("="), "test payload must actually need padding")
        assertFalse(unpadded.split(".")[1].endsWith("="))
        assertParsed(setOf(Role.SHOPPER), padded)
        assertParsed(setOf(Role.SHOPPER), unpadded)
    }

    @Test
    fun `characters of the URL safe alphabet decode`() {
        val json = """{"x":"????>>>>","realm_access":{"roles":["admin"]}}"""
        val token = unsignedJwt(json)

        assertTrue(token.split(".")[1].any { it == '_' || it == '-' }, "test payload must use the URL safe alphabet")
        assertParsed(setOf(Role.ADMIN), token)
    }

    @Test
    fun `two parts are unreadable`() = assertUnreadable("header.payload")

    @Test
    fun `four parts are unreadable`() = assertUnreadable("${jwtWithRoles("shopper")}.extra")

    @Test
    fun `invalid Base64 is unreadable`() = assertUnreadable("e30.@@@not-base64@@@.sig")

    @Test
    fun `a payload that is not JSON is unreadable`() = assertUnreadable(unsignedJwt("this is not json"))

    @Test
    fun `a payload that is a JSON array is unreadable`() = assertUnreadable(unsignedJwt("""["shopper"]"""))

    @Test
    fun `a payload that is a JSON string is unreadable`() = assertUnreadable(unsignedJwt("\"shopper\""))

    @Test
    fun `the empty string is unreadable`() = assertUnreadable("")

    @Test
    fun `an empty payload part is unreadable`() = assertUnreadable("e30..sig")
}
