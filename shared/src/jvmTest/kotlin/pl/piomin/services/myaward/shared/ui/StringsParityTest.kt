package pl.piomin.services.myaward.shared.ui

import org.w3c.dom.Element
import pl.piomin.services.myaward.shared.uimodel.UiMessage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Reads the Compose resource catalogs straight from the source tree (the working directory of a
 * Gradle test task is the `shared` project). Every [UiMessage] needs an English entry.
 */
class StringsParityTest {
    private val resources = File("src/commonMain/composeResources")

    /** Resource name to raw value of one catalog; empty map when the catalog does not exist. */
    private fun catalog(directory: String): Map<String, String> {
        val file = File(resources, "$directory/strings.xml")
        assertTrue(file.isFile, "missing catalog: ${file.path}")
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length)
            .map { nodes.item(it) as Element }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private val placeholder = Regex("%(\\d+\\$)?[sd]")

    /** Every difference between two catalogs: keys in one only, blank values, placeholder counts. */
    private fun parityProblems(
        english: Map<String, String>,
        bosnian: Map<String, String>,
    ): List<String> {
        val problems = mutableListOf<String>()
        (english.keys - bosnian.keys).forEach { problems += "key only in English: $it" }
        (bosnian.keys - english.keys).forEach { problems += "key only in Bosnian: $it" }
        (english.keys intersect bosnian.keys).forEach { key ->
            val en = english.getValue(key)
            val bs = bosnian.getValue(key)
            if (en.isBlank()) problems += "blank English value: $key"
            if (bs.isBlank()) problems += "blank Bosnian value: $key"
            if (placeholder.findAll(en).count() != placeholder.findAll(bs).count()) problems += "placeholder count differs: $key"
        }
        return problems
    }

    @Test
    fun everyUiMessageHasAnEnglishEntry() {
        val english = catalog("values")

        val missing = UiMessage.entries.map { it.key }.filter { it !in english }

        assertTrue(missing.isEmpty(), "UiMessage keys without an English string: $missing")
    }

    @Test
    fun englishAndBosnianCatalogsAgree() {
        val problems = parityProblems(catalog("values"), catalog("values-bs"))

        assertTrue(problems.isEmpty(), "catalog differences: $problems")
    }

    @Test
    fun noBosnianValueIsBlank() {
        assertEquals(emptySet(), catalog("values-bs").filterValues { it.isBlank() }.keys)
    }

    // ---- the comparison itself must catch each kind of drift ----

    @Test
    fun aKeyInOnlyOneCatalogIsReportedInBothDirections() {
        val base = mapOf("a" to "A", "b" to "B")

        assertTrue(parityProblems(base + ("c" to "C"), base).any { "c" in it })
        assertTrue(parityProblems(base, base + ("c" to "C")).any { "c" in it })
    }

    @Test
    fun aBlankValueIsReported() {
        assertTrue(parityProblems(mapOf("a" to "A"), mapOf("a" to "  ")).isNotEmpty())
        assertTrue(parityProblems(mapOf("a" to ""), mapOf("a" to "A")).isNotEmpty())
    }

    @Test
    fun aDifferentPlaceholderCountIsReported() {
        assertTrue(parityProblems(mapOf("a" to "For %1\$s"), mapOf("a" to "Za")).isNotEmpty())
        assertTrue(parityProblems(mapOf("a" to "For %1\$s"), mapOf("a" to "Za %1\$s %2\$s")).isNotEmpty())
        assertTrue(parityProblems(mapOf("a" to "For %1\$s"), mapOf("a" to "Za %1\$s")).isEmpty())
    }

    @Test
    fun identicalCatalogsHaveNoProblems() {
        val catalog = mapOf("a" to "A", "b" to "B %1\$s")

        assertTrue(parityProblems(catalog, catalog).isEmpty())
    }

    @Test
    fun noEnglishValueIsBlank() {
        val blank = catalog("values").filterValues { it.isBlank() }.keys

        assertEquals(emptySet(), blank)
    }
}
