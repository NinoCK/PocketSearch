package com.bestassistant.skills

import com.fastsearch.R
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * [Texts] read straight from the app's `res/values/strings.xml`, so tests check the sentences
 * PocketSearch really says. The clock is 24-hour without a leading zero ("7:05", "19:30").
 */
class StringsXml : Texts {

    override val locale: Locale = Locale.ENGLISH

    override fun get(id: Int, vararg args: Any): String = format(strings.getValue(name(R.string::class.java, id)), args)

    override fun plural(id: Int, count: Int, vararg args: Any): String {
        val forms = plurals.getValue(name(R.plurals::class.java, id))
        return format(forms[if (count == 1) "one" else "other"] ?: forms.getValue("other"), args)
    }

    override fun array(id: Int): List<String> = arrays.getValue(name(R.array::class.java, id))

    override fun clock(hour: Int, minute: Int): String = String.format(Locale.ROOT, "%d:%02d", hour, minute)

    private fun format(template: String, args: Array<out Any>) = if (args.isEmpty()) template else String.format(locale, template, *args)

    private companion object {
        val document: Element by lazy {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/strings.xml")).documentElement
        }

        fun children(parent: Element, tag: String): List<Element> {
            val nodes = parent.getElementsByTagName(tag)
            return (0 until nodes.length).map { nodes.item(it) as Element }
        }

        /** As Android reads a resource: escapes undone, outer quotes dropped, runs of spaces collapsed. */
        fun text(element: Element): String {
            val raw = element.textContent.trim()
            val unquoted = if (raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"')) raw.substring(1, raw.length - 1) else raw.replace(Regex("\\s+"), " ")
            return unquoted.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\@", "@").replace("\\?", "?")
        }

        val strings: Map<String, String> by lazy { children(document, "string").associate { it.getAttribute("name") to text(it) } }

        val plurals: Map<String, Map<String, String>> by lazy {
            children(document, "plurals").associate { p -> p.getAttribute("name") to children(p, "item").associate { it.getAttribute("quantity") to text(it) } }
        }

        val arrays: Map<String, List<String>> by lazy {
            children(document, "string-array").associate { a -> a.getAttribute("name") to children(a, "item").map(::text) }
        }

        /** The resource's name, from the generated R class. */
        fun name(type: Class<*>, id: Int): String =
            type.fields.firstOrNull { it.getInt(null) == id }?.name ?: error("No resource $id in ${type.simpleName}")
    }
}
