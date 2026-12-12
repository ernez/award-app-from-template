package pl.piomin.services.myaward.shared.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * D-02: the client ids, redirect URIs and scope-mapped roles of the two apps exist in the realm
 * file, in the apps and in the backend audience. This test makes a drift between the realm file and
 * [AppIdentity] fail the build. The working directory of a Gradle test task is the `shared` project.
 */
class AppIdentityRealmTest {
    private val realmFile = File("../deploy/keycloak/myaward-realm.json")
    // Line endings are normalised so multi-line mutation targets match on every checkout.
    private val realmText: String by lazy { realmFile.readText(Charsets.UTF_8).replace("\r\n", "\n") }

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    /** The assertion under test: throws [AssertionError] when the realm disagrees with [identity]. */
    private fun assertRealmMatches(
        realm: JsonObject,
        identity: AppIdentity,
    ) {
        val clients = realm.getValue("clients").jsonArray.map { it.jsonObject }
        val client = clients.singleOrNull { it.getValue("clientId").jsonPrimitive.content == identity.clientId }
        assertTrue(client != null, "client ${identity.clientId} is not defined exactly once in the realm")

        assertTrue(client.getValue("publicClient").jsonPrimitive.boolean, "client ${identity.clientId} must be public")
        assertEquals(
            listOf(identity.redirectUri),
            client.getValue("redirectUris").jsonArray.map { it.jsonPrimitive.content },
            "redirect URIs of ${identity.clientId} must be exactly the app redirect URI",
        )

        val mappings =
            realm.getValue("scopeMappings").jsonArray
                .map { it.jsonObject }
                .filter { it.getValue("client").jsonPrimitive.content == identity.clientId }
        assertEquals(1, mappings.size, "exactly one scope mapping for ${identity.clientId}")
        assertEquals(
            listOf(identity.role.claim),
            mappings.single().getValue("roles").jsonArray.map { it.jsonPrimitive.content },
            "the scope-mapped roles of ${identity.clientId} must be exactly the app role",
        )
    }

    /** A copy of the realm text with [from] replaced by [to]; fails if [from] is absent (a dead mutation). */
    private fun mutated(
        from: String,
        to: String,
    ): JsonObject {
        assertTrue(from in realmText, "mutation target not found in the realm file: $from")
        return parse(realmText.replace(from, to))
    }

    // ---- positive ----

    @Test
    fun customerIdentityMatchesTheRealm() = assertRealmMatches(parse(realmText), AppIdentity.CUSTOMER)

    @Test
    fun shopperIdentityMatchesTheRealm() = assertRealmMatches(parse(realmText), AppIdentity.SHOPPER)

    @Test
    fun identitiesAreDistinctAndTheirRedirectUrisUseTheCallbackPath() {
        assertEquals("pl.piomin.services.myaward.customer://oauth/callback", AppIdentity.CUSTOMER.redirectUri)
        assertEquals("pl.piomin.services.myaward.shopper://oauth/callback", AppIdentity.SHOPPER.redirectUri)
        assertEquals(Role.CUSTOMER, AppIdentity.CUSTOMER.role)
        assertEquals(Role.SHOPPER, AppIdentity.SHOPPER.role)
        assertTrue(AppIdentity.CUSTOMER.clientId != AppIdentity.SHOPPER.clientId)
    }

    // ---- negative: the same assertion fails on a mutated realm ----

    @Test
    fun renamedClientFails() {
        val realm = mutated("\"clientId\": \"myaward-customer\"", "\"clientId\": \"myaward-customer-renamed\"")

        assertFailsWith<AssertionError> { assertRealmMatches(realm, AppIdentity.CUSTOMER) }
    }

    @Test
    fun differentRedirectSchemeFails() {
        val realm = mutated("\"redirectUris\": [\"pl.piomin.services.myaward.shopper://oauth/callback\"]", "\"redirectUris\": [\"pl.piomin.services.myaward.other://oauth/callback\"]")

        assertFailsWith<AssertionError> { assertRealmMatches(realm, AppIdentity.SHOPPER) }
    }

    @Test
    fun anExtraRedirectUriFails() {
        val realm =
            mutated(
                "\"redirectUris\": [\"pl.piomin.services.myaward.customer://oauth/callback\"]",
                "\"redirectUris\": [\"pl.piomin.services.myaward.customer://oauth/callback\", \"https://example.test/*\"]",
            )

        assertFailsWith<AssertionError> { assertRealmMatches(realm, AppIdentity.CUSTOMER) }
    }

    @Test
    fun wrongScopeMappedRoleFails() {
        val realm = mutated("{ \"client\": \"myaward-shopper\", \"roles\": [\"shopper\"] }", "{ \"client\": \"myaward-shopper\", \"roles\": [\"customer\"] }")

        assertFailsWith<AssertionError> { assertRealmMatches(realm, AppIdentity.SHOPPER) }
    }

    @Test
    fun anAdditionalScopeMappedRoleFails() {
        val realm = mutated("{ \"client\": \"myaward-customer\", \"roles\": [\"customer\"] }", "{ \"client\": \"myaward-customer\", \"roles\": [\"customer\", \"admin\"] }")

        assertFailsWith<AssertionError> { assertRealmMatches(realm, AppIdentity.CUSTOMER) }
    }

    @Test
    fun aConfidentialClientFails() {
        val realm =
            mutated(
                "\"clientId\": \"myaward-customer\",\n      \"name\": \"My Award customer app\",\n      \"enabled\": true,\n      \"publicClient\": true",
                "\"clientId\": \"myaward-customer\",\n      \"name\": \"My Award customer app\",\n      \"enabled\": true,\n      \"publicClient\": false",
            )

        assertFailsWith<AssertionError> { assertRealmMatches(realm, AppIdentity.CUSTOMER) }
    }

    @Test
    fun theMutationHelperItselfRejectsADeadMutation() {
        assertFailsWith<AssertionError> { mutated("this text is not in the realm file", "x") }
    }
}
