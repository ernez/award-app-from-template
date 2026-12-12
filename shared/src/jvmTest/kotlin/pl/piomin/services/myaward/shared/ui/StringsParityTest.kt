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

    @Test
    fun everyUiMessageHasAnEnglishEntry() {
        val english = catalog("values")

        val missing = UiMessage.entries.map { it.key }.filter { it !in english }

        assertTrue(missing.isEmpty(), "UiMessage keys without an English string: $missing")
    }

    @Test
    fun noEnglishValueIsBlank() {
        val blank = catalog("values").filterValues { it.isBlank() }.keys

        assertEquals(emptySet(), blank)
    }
}
