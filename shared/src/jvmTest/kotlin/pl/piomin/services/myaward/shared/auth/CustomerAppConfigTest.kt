package pl.piomin.services.myaward.shared.auth

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Static checks of the Customer Android module (plan 01-11): its identity equals [AppIdentity.CUSTOMER]
 * (and so the realm, see [AppIdentityRealmTest]) and differs from the Shopper app's, the main manifest
 * allows no plain-HTTP traffic, no backup and exactly one permission, plain HTTP exists only for
 * localhost in the debug variant, the release configuration has no default for the issuer or the API
 * origin, and the app has no scanner (D-03). Each rule is an assertion function; the negative tests
 * feed it a mutated copy of the real file and expect it to fail.
 * The working directory of a Gradle test task is the `shared` project.
 */
class CustomerAppConfigTest {
    private val root = File("..")
    private val module = File(root, "androidApp-customer")

    private fun read(relative: String): String =
        File(module, relative).readText(Charsets.UTF_8).replace("\r\n", "\n")

    private val buildScript by lazy { read("build.gradle.kts") }
    private val composeScript by lazy {
        File(root, "composeApp-customer/build.gradle.kts").readText(Charsets.UTF_8).replace("\r\n", "\n")
    }
    private val shopperScript by lazy {
        File(root, "androidApp-shopper/build.gradle.kts").readText(Charsets.UTF_8).replace("\r\n", "\n")
    }
    private val mainManifest by lazy { read("src/main/AndroidManifest.xml") }
    private val debugManifest by lazy { read("src/debug/AndroidManifest.xml") }
    private val networkConfig by lazy { read("src/debug/res/xml/network_security_config.xml") }
    private val extractionRules by lazy { read("src/main/res/xml/data_extraction_rules.xml") }

    private val identity = AppIdentity.CUSTOMER

    // --- assertion functions (the rules) -------------------------------------------------------

    private fun schemeOf(script: String, pattern: String): String? =
        Regex(pattern).find(script)?.groupValues?.get(1)

    private fun assertIdentity(script: String) {
        val applicationId = schemeOf(script, """applicationId\s*=\s*"([^"]+)"""")
        val placeholder = schemeOf(script, """manifestPlaceholders\["oidcRedirectScheme"]\s*=\s*"([^"]+)"""")
        assertEquals(identity.redirectScheme, applicationId, "applicationId must equal the app identity scheme")
        assertEquals(identity.redirectScheme, placeholder, "oidcRedirectScheme must equal the app identity scheme")
    }

    /** Two apps on one phone must not share a redirect scheme or an application id (T-01-46). */
    private fun assertDistinctFromShopper(customer: String, shopper: String) {
        val customerScheme = schemeOf(customer, """manifestPlaceholders\["oidcRedirectScheme"]\s*=\s*"([^"]+)"""")
        val shopperScheme = schemeOf(shopper, """manifestPlaceholders\["oidcRedirectScheme"]\s*=\s*"([^"]+)"""")
        val customerId = schemeOf(customer, """applicationId\s*=\s*"([^"]+)"""")
        val shopperId = schemeOf(shopper, """applicationId\s*=\s*"([^"]+)"""")
        assertTrue(customerScheme != null && shopperScheme != null, "both scripts must declare a redirect scheme")
        assertNotEquals(shopperScheme, customerScheme, "the Customer redirect scheme must differ from the Shopper's")
        assertNotEquals(shopperId, customerId, "the Customer application id must differ from the Shopper's")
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
        assertEquals(
            setOf("android.permission.INTERNET"),
            permissions,
            "the Customer app requests exactly INTERNET, found $permissions",
        )
        assertTrue(!manifest.contains("uses-feature"), "the Customer app declares no hardware feature")
    }

    /** D-03: no scanner library, camera permission or camera feature anywhere in the Customer modules. */
    private fun assertNoScanner(vararg files: String) {
        for (text in files) {
            val lower = text.lowercase()
            assertTrue(!lower.contains("kscan"), "the Customer app must not depend on the scanner library")
            assertTrue(!lower.contains("camera"), "the Customer app must not mention the camera")
            assertTrue(!lower.contains("scanner"), "the Customer app must not depend on a scanner")
        }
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
    fun `identity of the application module equals the customer app identity`() = assertIdentity(buildScript)

    @Test
    fun `the customer scheme and application id differ from the shopper ones`() =
        assertDistinctFromShopper(buildScript, shopperScript)

    @Test
    fun `the identity constants differ between the two apps`() {
        assertNotEquals(AppIdentity.SHOPPER.redirectScheme, identity.redirectScheme)
        assertNotEquals(AppIdentity.SHOPPER.clientId, identity.clientId)
        assertNotEquals(AppIdentity.SHOPPER.role, identity.role)
    }

    @Test
    fun `main manifest disables backup and allows no plain HTTP`() = assertMainManifestHardened(mainManifest)

    @Test
    fun `main manifest requests only the internet permission`() = assertLeastPrivilege(mainManifest)

    @Test
    fun `the customer modules contain no scanner and no camera`() =
        assertNoScanner(buildScript, composeScript, mainManifest, debugManifest)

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
        assertTrue(mutated != mainManifest, "the mutation must change the manifest")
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
        assertTrue(mutated != mainManifest, "the mutation must change the manifest")
        assertFailsWith<AssertionError> { assertMainManifestHardened(mutated) }
    }

    @Test
    fun `mutation - the camera permission added is detected`() {
        val mutated =
            mainManifest.replace(
                "<uses-permission android:name=\"android.permission.INTERNET\" />",
                "<uses-permission android:name=\"android.permission.INTERNET\" />" +
                    "<uses-permission android:name=\"android.permission.CAMERA\" />",
            )
        assertTrue(mutated != mainManifest, "the mutation must change the manifest")
        assertFailsWith<AssertionError> { assertLeastPrivilege(mutated) }
        assertFailsWith<AssertionError> { assertNoScanner(mutated) }
    }

    @Test
    fun `mutation - another extra permission is detected`() {
        val mutated =
            mainManifest.replace(
                "<uses-permission android:name=\"android.permission.INTERNET\" />",
                "<uses-permission android:name=\"android.permission.INTERNET\" />" +
                    "<uses-permission android:name=\"android.permission.READ_CONTACTS\" />",
            )
        assertFailsWith<AssertionError> { assertLeastPrivilege(mutated) }
    }

    @Test
    fun `mutation - a scanner dependency in the compose module is detected`() {
        val mutated = composeScript.replace("implementation(libs.koin.core)", "implementation(libs.koin.core)\n            implementation(libs.kscan)")
        assertTrue(mutated != composeScript, "the mutation must change the script")
        assertFailsWith<AssertionError> { assertNoScanner(mutated) }
    }

    @Test
    fun `mutation - a customer scheme equal to the shopper scheme is detected`() {
        val shopperScheme = AppIdentity.SHOPPER.redirectScheme
        val mutated =
            buildScript.replace(
                "manifestPlaceholders[\"oidcRedirectScheme\"] = \"${identity.redirectScheme}\"",
                "manifestPlaceholders[\"oidcRedirectScheme\"] = \"$shopperScheme\"",
            )
        assertTrue(mutated != buildScript, "the mutation must change the script")
        assertFailsWith<AssertionError> { assertDistinctFromShopper(mutated, shopperScript) }
        assertFailsWith<AssertionError> { assertIdentity(mutated) }
    }

    @Test
    fun `mutation - a customer application id equal to the shopper one is detected`() {
        val mutated =
            buildScript.replace(
                "applicationId = \"${identity.redirectScheme}\"",
                "applicationId = \"${AppIdentity.SHOPPER.redirectScheme}\"",
            )
        assertTrue(mutated != buildScript, "the mutation must change the script")
        assertFailsWith<AssertionError> { assertDistinctFromShopper(mutated, shopperScript) }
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
        assertTrue(mutated != extractionRules, "the mutation must change the rules")
        assertFailsWith<AssertionError> { assertExtractionExcludesAll(mutated) }
    }
}
