package com.bestassistant.skills

import com.fastsearch.R
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * [Texts] read from the app's own `strings.xml` the way Android reads it (quotes, escapes,
 * whitespace, English plurals), with a 24-hour clock: replies as the user would hear them.
 */
class StringsXml : Texts {

    override val locale: Locale = Locale.US

    override fun get(id: Int, vararg args: Any): String {
        val raw = strings.getValue(name(id, R.string::class.java))
        return if (args.isEmpty()) raw else String.format(locale, raw, *args)
    }

    override fun plural(id: Int, count: Int, vararg args: Any): String {
        val forms = plurals.getValue(name(id, R.plurals::class.java))
        val raw = (if (count == 1) forms["one"] else null) ?: forms.getValue("other")
        return String.format(locale, raw, *args)
    }

    override fun array(id: Int): List<String> = arrays.getValue(name(id, R.array::class.java))

    override fun clock(hour: Int, minute: Int): String = String.format(Locale.ROOT, "%d:%02d", hour, minute)

    private companion object {
        val values: Element by lazy {
            val file = listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml").map(::File).first { it.exists() }
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        }

        val strings: Map<String, String> by lazy {
            elements(values, "string").associate { it.getAttribute("name") to text(it) }
        }

        val plurals: Map<String, Map<String, String>> by lazy {
            elements(values, "plurals").associate { plural ->
                plural.getAttribute("name") to elements(plural, "item").associate { it.getAttribute("quantity") to text(it) }
            }
        }

        val arrays: Map<String, List<String>> by lazy {
            elements(values, "string-array").associate { array -> array.getAttribute("name") to elements(array, "item").map(::text) }
        }

        fun elements(parent: Element, tag: String): List<Element> =
            parent.getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

        fun name(id: Int, type: Class<*>): String =
            type.fields.first { it.getInt(null) == id }.name

        /** As aapt compiles it: quoted text kept as is, otherwise whitespace collapsed; then the escapes. */
        fun text(element: Element): String {
            val content = element.textContent
            val quoted = content.length >= 2 && content.startsWith('"') && content.endsWith('"')
            val raw = if (quoted) content.substring(1, content.length - 1) else content.replace(Regex("\\s+"), " ").trim()
            val out = StringBuilder()
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '\\' && i + 1 < raw.length) {
                    when (val next = raw[i + 1]) {
                        'n' -> out.append('\n')
                        't' -> out.append('\t')
                        else -> out.append(next)
                    }
                    i += 2
                } else {
                    out.append(c)
                    i++
                }
            }
            return out.toString()
        }
    }
}
