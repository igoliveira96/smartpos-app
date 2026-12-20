package com.igorgoulart.smartpos.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class LocalizationCatalogTest {
    private val resources = File("src/main/res").takeIf { it.isDirectory } ?: File("app/src/main/res")
    private val placeholder = Regex("%([0-9]+)\\$([sd])")

    private fun catalog(directory: String): Map<String, Map<String, String>> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(resources, "$directory/strings.xml")).documentElement
        return buildMap {
            for (index in 0 until root.childNodes.length) {
                val element = root.childNodes.item(index) as? Element ?: continue
                if (element.getAttribute("translatable") == "false") continue
                val values = if (element.tagName == "plurals") buildMap {
                    val items = element.getElementsByTagName("item")
                    for (itemIndex in 0 until items.length) {
                        val item = items.item(itemIndex) as Element
                        put(item.getAttribute("quantity"), item.textContent)
                    }
                } else mapOf("string" to element.textContent)
                val name = element.getAttribute("name")
                assertNull("Duplicate resource $directory/$name", put(name, values))
            }
        }
    }

    @Test fun `all translated resources and plural forms exist with matching format arguments`() {
        val portuguese = catalog("values")
        assertTrue(portuguese.size > 200)
        // An explicit pt catalog wins over secondary English device preferences.
        assertEquals(portuguese, catalog("values-pt"))
        for (language in listOf("en", "es")) {
            val translated = catalog("values-$language")
            assertEquals("Catalog keys for $language", portuguese.keys, translated.keys)
            for ((key, forms) in portuguese) {
                val targetForms = translated.getValue(key)
                assertTrue("Plural forms $language/$key", targetForms.keys.containsAll(forms.keys - "many"))
                for ((form, text) in targetForms) {
                    val source = forms[form] ?: forms.getValue("other")
                    assertTrue("Empty $language/$key/$form", text.isNotBlank())
                    fun placeholders(value: String) = placeholder.findAll(value).map { it.value }.sorted().toList()
                    assertEquals("Format arguments $language/$key/$form", placeholders(source), placeholders(text))
                }
            }
        }
    }
}
