package pl.piomin.services.myaward.shared.auth

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Static checks of the Shopper Android module (plan 01-10): its identity equals [AppIdentity.SHOPPER]
 * (and so the realm, see [AppIdentityRealmTest]), the main manifest allows no plain-HTTP traffic and
 * no backup, plain HTTP exists only for localhost in the debug variant, and the release configuration
 * has no default for the issuer or the API origin. Each rule is an assertion function; the negative
 * tests feed it a mutated copy of the real file and expect it to fail.
 * The working directory of a Gradle test task is the `shared` project.
 */
class ShopperAppConfigTest {
    private val root = File("..")
    private val module = File(root, "androidApp-shopper")

    private fun read(relative: String): String =
        File(module, relative).readText(Charsets.UTF_8).replace("\r\n", "\n")

    private val buildScript by lazy { read("build.gradle.kts") }
    private val mainManifest by lazy { read("src/main/AndroidManifest.xml") }
    private val debugManifest by lazy { read("src/debug/AndroidManifest.xml") }
    private val networkConfig by lazy { read("src/debug/res/xml/network_security_config.xml") }
    private val extractionRules by lazy { read("src/main/res/xml/data_extraction_rules.xml") }

    private val identity = AppIdentity.SHOPPER

    // --- assertion functions (the rules) -------------------------------------------------------

    private fun assertIdentity(script: String) {
        val applicationId = Regex("""applicationId\s*=\s*"([^"]+)"""").find(script)?.groupValues?.get(1)
        val placeholder =
            Regex("""manifestPlaceholders\["oidcRedirectScheme"]\s*=\s*"([^"]+)"""").find(script)?.groupValues?.get(1)
        assertEquals(identity.redirectScheme, applicationId, "applicationId must equal the app identity scheme")
        assertEquals(identity.redirectScheme, placeholder, "oidcRedirectScheme must equal the app identity scheme")
    }

    private fun assertMainManifestHardened(manifest: String) {
        assertTrue(Regex("""android:allowBackup\s*=\s*"false"""").containsMatchIn(manifest), "allowBackup must be false")
        assertTrue(
            Regex("""android:dataExtractionRules\s*=\s*"@xml/data_extraction_rules"""").containsMatchIn(manifest),
            "data extraction rules must be set",
        )
        assertTrue(!manifest.contains("usesCleartextTraffic"), "the main manifest must not touch usesCleartextTraffic")
        assertTrue(!manifest.contains("networkSecurityConfig"), "the main manifest must not set a network security config")
        assertTrue(!manifest.contains("debuggable"), "the main manifest must not set debuggable")
    }

    private fun usesPermissions(manifest: String): Set<String> =
        Regex("""<uses-permission[^>]*android:name\s*=\s*"([^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toSet()

    private fun assertLeastPrivilege(manifest: String) {
        val permissions = usesPermissions(manifest)
        assertTrue(
            permissions == setOf("android.permission.INTERNET", "android.permission.CAMERA"),
            "the app requests exactly INTERNET and CAMERA, found $permissions",
        )
    }

    private fun assertDebugOverlay(manifest: String) {
        assertTrue(
            Regex("""android:networkSecurityConfig\s*=\s*"@xml/network_security_config"""").containsMatchIn(manifest),
            "the debug manifest must point at the debug network security config",
        )
        assertTrue(!manifest.contains("usesCleartextTraffic"), "the debug manifest must not blanket-enable plain HTTP")
    }

    /** Plain HTTP only for the domain `localhost`, no other domain entry, no base-config permission. */
    private fun assertCleartextOnlyForLocalhost(xml: String) {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        val root = document.documentElement
        assertEquals("network-security-config", root.tagName)

        val baseConfigs = root.getElementsByTagName("base-config")
        for (i in 0 until baseConfigs.length) {
            val value = (baseConfigs.item(i) as Element).getAttribute("cleartextTrafficPermitted")
            assertTrue(value != "true", "base-config must not permit plain HTTP")
        }
        val domainConfigs = root.getElementsByTagName("domain-config")
        assertEquals(1, domainConfigs.length, "exactly one domain-config is allowed")
        val config = domainConfigs.item(0) as Element
        assertEquals("true", config.getAttribute("cleartextTrafficPermitted"))
        val domains = config.getElementsByTagName("domain")
        assertEquals(1, domains.length, "exactly one domain is allowed")
        val domain = domains.item(0) as Element
        assertEquals("localhost", domain.textContent.trim(), "plain HTTP only for localhost")
        assertEquals("false", domain.getAttribute("includeSubdomains"), "no subdomains")
        assertEquals(0, root.getElementsByTagName("certificates").length + root.getElementsByTagName("trust-anchors").length)
    }

    /**
     * The release variant reads both values through the failing provider and has no literal default;
     * a URL anywhere in the script may only be a localhost debug default.
     */
    private fun assertReleaseHasNoDefault(script: String) {
        for (name in listOf("OIDC_ISSUER", "API_BASE_URL")) {
            assertTrue(
                Regex("""if \(release\) releaseValue\("$name"\) else debugValue\("$name", "http://localhost:\d+""")
                    .containsMatchIn(script),
                "the release variant must read $name through releaseValue and only the debug variant may default",
            )
        }
        val function = script.substringAfter("fun releaseValue(", "").substringBefore("fun debugValue(")
        assertTrue(function.isNotBlank(), "releaseValue must exist")
        assertTrue(function.contains("throw GradleException"), "releaseValue must throw when the variable is unset")
        assertTrue(function.contains("providers.environmentVariable(name)"), "releaseValue must read the environment")
        assertTrue(!function.contains("localhost") && !function.contains("http"), "releaseValue must not default to a URL")
    }

    /** Debug defaults may point at localhost; any other host would be a baked-in endpoint. */
    private fun assertDebugDefaultsAreLocal(script: String) {
        val urls = Regex("""https?://[^"\s)]+""").findAll(script).map { it.value }.toList()
        assertTrue(urls.size == 2, "exactly the two debug defaults are expected, found $urls")
        assertTrue(urls.all { it.startsWith("http://localhost:") }, "debug defaults must be localhost only, found $urls")
    }

    private fun assertExtractionExcludesAll(rules: String) {
        for (section in listOf("cloud-backup", "device-transfer")) {
            val body = rules.substringAfter("<$section>", "").substringBefore("</$section>", "")
            assertTrue(body.isNotBlank(), "$section must exist")
            for (domain in listOf("root", "file", "database", "sharedpref", "external")) {
                assertTrue(
                    body.contains("""<exclude domain="$domain" path="." />"""),
                    "$section must exclude the $domain domain",
                )
            }
            assertTrue(!body.contains("<include"), "$section must not include anything")
        }
    }

    // --- the real files ------------------------------------------------------------------------

    @Test
    fun `identity of the application module equals the shopper app identity`() = assertIdentity(buildScript)

    @Test
    fun `main manifest disables backup and allows no plain HTTP`() = assertMainManifestHardened(mainManifest)

    @Test
    fun `main manifest requests only the camera and internet permissions`() = assertLeastPrivilege(mainManifest)

    @Test
    fun `debug overlay points at the network security config`() = assertDebugOverlay(debugManifest)

    @Test
    fun `plain HTTP is permitted for localhost only`() = assertCleartextOnlyForLocalhost(networkConfig)

    @Test
    fun `release variant has no default and fails when the variables are unset`() =
        assertReleaseHasNoDefault(buildScript)

    @Test
    fun `debug defaults are localhost only`() = assertDebugDefaultsAreLocal(buildScript)

    @Test
    fun `data extraction rules exclude every domain`() = assertExtractionExcludesAll(extractionRules)

    @Test
    fun `the redirect scheme is the one registered for the client in the realm`() {
        val realm = File(root, "deploy/keycloak/myaward-realm.json").readText(Charsets.UTF_8)
        assertTrue(
            realm.contains("\"${identity.redirectUri}\""),
            "the realm file must register ${identity.redirectUri}",
        )
    }

    // --- negative cases: a mutated copy must fail the same assertion ---------------------------

    @Test
    fun `mutation - cleartext enabled in the main manifest is detected`() {
        val mutated = mainManifest.replace("<application", "<application android:usesCleartextTraffic=\"true\"")
        assertFailsWith<AssertionError> { assertMainManifestHardened(mutated) }
    }

    @Test
    fun `mutation - a network security config in the main manifest is detected`() {
        val mutated = mainManifest.replace("<application", "<application android:networkSecurityConfig=\"@xml/x\"")
        assertFailsWith<AssertionError> { assertMainManifestHardened(mutated) }
    }

    @Test
    fun `mutation - backup enabled is detected`() {
        val mutated = mainManifest.replace("android:allowBackup=\"false\"", "android:allowBackup=\"true\"")
        assertFailsWith<AssertionError> { assertMainManifestHardened(mutated) }
    }

    @Test
    fun `mutation - an extra permission is detected`() {
        val mutated =
            mainManifest.replace(
                "<uses-permission android:name=\"android.permission.INTERNET\" />",
                "<uses-permission android:name=\"android.permission.INTERNET\" />" +
                    "<uses-permission android:name=\"android.permission.READ_CONTACTS\" />",
            )
        assertFailsWith<AssertionError> { assertLeastPrivilege(mutated) }
    }

    @Test
    fun `mutation - a different redirect scheme is detected`() {
        val mutated =
            buildScript.replace(
                "manifestPlaceholders[\"oidcRedirectScheme\"] = \"${identity.redirectScheme}\"",
                "manifestPlaceholders[\"oidcRedirectScheme\"] = \"pl.piomin.services.myaward.customer\"",
            )
        assertTrue(mutated != buildScript, "the mutation must change the script")
        assertFailsWith<AssertionError> { assertIdentity(mutated) }
    }

    @Test
    fun `mutation - a different application id is detected`() {
        val mutated = buildScript.replace("applicationId = \"${identity.redirectScheme}\"", "applicationId = \"com.example.other\"")
        assertTrue(mutated != buildScript, "the mutation must change the script")
        assertFailsWith<AssertionError> { assertIdentity(mutated) }
    }

    @Test
    fun `mutation - a second domain in the network security config is detected`() {
        val mutated = networkConfig.replace("</domain-config>", "<domain includeSubdomains=\"false\">example.com</domain></domain-config>")
        assertFailsWith<AssertionError> { assertCleartextOnlyForLocalhost(mutated) }
    }

    @Test
    fun `mutation - plain HTTP in the base config is detected`() {
        val mutated = networkConfig.replace("<domain-config", "<base-config cleartextTrafficPermitted=\"true\" /><domain-config")
        assertFailsWith<AssertionError> { assertCleartextOnlyForLocalhost(mutated) }
    }

    @Test
    fun `mutation - subdomains of localhost are detected`() {
        val mutated = networkConfig.replace("includeSubdomains=\"false\"", "includeSubdomains=\"true\"")
        assertFailsWith<AssertionError> { assertCleartextOnlyForLocalhost(mutated) }
    }

    @Test
    fun `mutation - a localhost default in the release variant is detected`() {
        val mutated =
            buildScript.replace(
                "if (release) releaseValue(\"OIDC_ISSUER\")",
                "if (release) debugValue(\"OIDC_ISSUER\", \"http://localhost:8080/realms/myaward\")",
            )
        assertTrue(mutated != buildScript, "the mutation must change the script")
        assertFailsWith<AssertionError> { assertReleaseHasNoDefault(mutated) }
    }

    @Test
    fun `mutation - a release provider that no longer throws is detected`() {
        val mutated = buildScript.replace("throw GradleException", "println")
        assertFailsWith<AssertionError> { assertReleaseHasNoDefault(mutated) }
    }

    @Test
    fun `mutation - a remote debug default is detected`() {
        val mutated = buildScript.replace("http://localhost:8081", "https://api.example.com")
        assertTrue(mutated != buildScript, "the mutation must change the script")
        assertFailsWith<AssertionError> { assertDebugDefaultsAreLocal(mutated) }
    }

    @Test
    fun `mutation - an include in the extraction rules is detected`() {
        val mutated = extractionRules.replace("<exclude domain=\"file\" path=\".\" />", "<include domain=\"file\" path=\".\" />")
        assertFailsWith<AssertionError> { assertExtractionExcludesAll(mutated) }
    }
}
