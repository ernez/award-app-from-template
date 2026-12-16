package pl.piomin.services.myaward.shared.auth

import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.types.CodeChallengeMethod
import kotlin.test.Test
import kotlin.test.assertEquals

class OidcSpikeTest {
    @Test
    fun `kmp-oidc client loads and builds on the JVM with the pinned Kotlin and Ktor`() {
        val client = OpenIdConnectClient(discoveryUri = "https://issuer.example.test/.well-known/openid-configuration") {
            clientId = "spike"
            redirectUri = "pl.example.app:/callback"
            scope = "openid"
            codeChallengeMethod = CodeChallengeMethod.S256
        }
        assertEquals("spike", client.config.clientId)
    }
}
