package io.github.derlocke_ng.kiwi

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Kiwi's own words are as short as the page's (kiwi-server's docs/design/look.md, "Words", and its
 * ui.TEXT_LIMITS): a button, a tab or a menu entry at most 30 characters, everything else at most
 * 80. Kiwi has no ⓘ for its own words, so nothing of its own is longer: what does not fit goes
 * into the docs. A placeholder (%1$s) counts as its own few characters.
 */
class ShortTextsTest {
    private val res = File("src/main/res/values/strings.xml")
    private val sources = File("src/main/kotlin")

    private fun strings(): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(res)
        val out = mutableMapOf<String, String>()
        val all = doc.documentElement.childNodes
        for (i in 0 until all.length) {
            val e = all.item(i) as? org.w3c.dom.Element ?: continue
            when (e.tagName) {
                "string" -> out[e.getAttribute("name")] = e.textContent
                "plurals" -> {
                    val items = e.getElementsByTagName("item")
                    for (j in 0 until items.length) {
                        val item = items.item(j) as org.w3c.dom.Element
                        out[e.getAttribute("name") + ":" + item.getAttribute("quantity")] = item.textContent
                    }
                }
            }
        }
        // Android's escapes are one character each
        return out.mapValues { (_, v) -> v.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n") }
    }

    /** The strings drawn as a button's words or a menu entry's, as the sources show them. */
    private fun labels(): Set<String> {
        val code = sources.walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        val button = Regex("""(?:Button|TextButton|OutlinedButton|FilledTonalButton|ElevatedButton)\([^\n]*?\{\s*Text\(stringResource\(R\.string\.(\w+)""")
        val entry = Regex("""DropdownMenuItem\([^\n]*?text = \{\s*Text\(stringResource\(R\.string\.(\w+)""")
        val tab = Regex("""label = \{\s*Text\(stringResource\((?:R\.string\.(\w+))""")
        return (button.findAll(code) + entry.findAll(code) + tab.findAll(code)).map { it.groupValues[1] }.toSet()
    }

    @Test
    fun `every string of Kiwi's own is short`() {
        val strings = strings()
        assertTrue("strings.xml was not read", strings.size > 100)
        val labels = labels()
        val long = strings.mapNotNull { (name, text) ->
            val most = if (name.substringBefore(':') in labels) 30 else 80
            if (text.length > most) "$name (${text.length} > $most): $text" else null
        }
        assertTrue("Too long (look.md, Words):\n" + long.joinToString("\n"), long.isEmpty())
    }
}
