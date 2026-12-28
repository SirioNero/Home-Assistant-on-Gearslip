package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** I testi della porta nelle nove lingue: ci sono tutti, con gli stessi segnaposto, e quello che esce ci sta. */
class StringsTest {

    private val folders = File("src/main/res").listFiles { file -> File(file, "strings.xml").isFile }!!.sortedBy { it.name }

    /** I testi "door_" di una lingua; di un plurale, uno per forma. */
    private fun texts(folder: File): Map<String, String> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(folder, "strings.xml")).documentElement
        val texts = LinkedHashMap<String, String>()
        for (i in 0 until root.childNodes.length) {
            val item = root.childNodes.item(i) as? Element ?: continue
            val name = item.getAttribute("name").takeIf { it.startsWith("door_") } ?: continue
            if (item.getAttribute("translatable") == "false") continue
            if (item.tagName == "string") texts[name] = item.textContent
            else item.getElementsByTagName("item").let { forms ->
                for (j in 0 until forms.length) texts[name + "/" + (forms.item(j) as Element).getAttribute("quantity")] = forms.item(j).textContent
            }
        }
        return texts
    }

    private val all = folders.associate { it.name to texts(it) }

    @Test
    fun `nove lingue, con gli stessi testi e gli stessi segnaposto`() {
        assertEquals(setOf("values", "values-de", "values-el", "values-es", "values-fr", "values-it", "values-pt", "values-ru", "values-zh"), all.keys)
        val holder = Regex("""%\d\$[sd]""")
        val english = all.getValue("values")
        assertTrue(english.size > 20)
        for ((language, texts) in all) {
            assertEquals(language, english.keys.filter { "/" !in it }, texts.keys.filter { "/" !in it })
            assertTrue(language, "door_found/other" in texts)
            for ((name, text) in texts) {
                val same = english[name.substringBefore('/')] ?: english.getValue("door_found/other")
                assertEquals("$language $name", holder.findAll(same).map { it.value }.sorted().toList(), holder.findAll(text).map { it.value }.sorted().toList())
                assertTrue("$language $name", text.isNotBlank() && text == text.trim())
                assertFalse("un apostrofo dritto Android lo toglie: $language $name", text.contains('\''))
            }
        }
        assertEquals(setOf("one", "few", "many", "other"), all.getValue("values-ru").keys.filter { "/" in it }.map { it.substringAfter('/') }.toSet())
    }

    @Test
    fun `quello che dice una cosa che non si comanda ci sta in una colonna del patto`() {
        for ((language, texts) in all) {
            val text = texts.getValue("door_not_from_here")
            assertTrue("$language: $text è di ${text.length}", text.length in 1..VALUE)
        }
    }

    @Test
    fun `l'aiuto degli elenchi dice in ogni lingua che la voce resta anche nella cronologia di Home Assistant`() {
        for ((language, texts) in all) {
            val help = texts.getValue("door_lists_help")
            // Home Assistant una volta per l'elenco e una per la cronologia, coi giorni che la tiene di solito.
            assertTrue("$language: $help", help.split("Home Assistant").size >= 3 && "10" in help && "0.9" in help)
        }
    }

    @Test
    fun `ogni testo è tradotto`() {
        val english = all.getValue("values")
        for ((language, texts) in all - "values") for ((name, text) in texts) {
            assertFalse("$language $name è rimasto in inglese", text == english[name])
        }
    }
}
