package com.bestassistant.commands.match

import java.util.Locale

/** What every matcher reads requests with: normalising them, their words, and cutting words out. */
internal object Words {

    private val politePrefixes = listOf(
        "hey assistant ", "ok assistant ", "ok pocket ", "okay pocket ", "hey pocket ", "pocket ", "hey ", "ok ", "okay ", "please ", "can you ", "could you ",
        "would you ", "will you ", "can u ", "i want to ", "i'd like to ", "i need to ", "go ahead and ",
        "just ", "quickly ",
    )
    private val politeSuffixes = listOf(" please", " for me", " thanks", " thank you", " right now", " now")

    /** A comma that ends a word, as opposed to one inside a number. */
    private val wordComma = Regex(",(?=\\s|$)")

    /** A run of whitespace, collapsed to one space. */
    val spaces = Regex("\\s+")

    internal fun normalize(input: String): String {
        var text = input.trim().lowercase(Locale.ROOT)
            .replace('’', '\'')
            // Commas between words are punctuation ("hey, set a timer"); inside numbers they're decimals.
            .replace(wordComma, " ")
            .replace(spaces, " ")
            .trimEnd('?', '!', '.', ',', ' ')
        var changed = true
        while (changed) {
            changed = false
            for (prefix in politePrefixes) {
                if (text.startsWith(prefix) && text.length > prefix.length) {
                    text = text.removePrefix(prefix).trimStart(',', ' ')
                    changed = true
                }
            }
            for (suffix in politeSuffixes) {
                if (text.endsWith(suffix) && text.length > suffix.length) {
                    text = text.removeSuffix(suffix).trimEnd(',', ' ')
                    changed = true
                }
            }
        }
        return text
    }

    fun words(text: String) = text.split(' ').filter { it.isNotEmpty() }

    /** True when every word of [text] is in [allowed]; used to reject sentences with extra intent. */
    fun onlyWords(text: String, allowed: Set<String>) = words(text).all { it in allowed }

    fun leftover(words: List<String>, fillers: Set<String>): String? =
        words.filter { it !in fillers }.joinToString(" ").trim().takeIf { it.isNotEmpty() }

    /** Removes the words of [phrase] where they first appear, returning where that was, or -1. */
    fun MutableList<String>.cut(phrase: String): Int {
        val parts = phrase.split(' ')
        for (i in 0..size - parts.size) {
            if (subList(i, i + parts.size) == parts) {
                repeat(parts.size) { removeAt(i) }
                return i
            }
        }
        return -1
    }
}
