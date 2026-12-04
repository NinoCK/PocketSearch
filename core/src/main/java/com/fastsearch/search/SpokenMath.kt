package com.fastsearch.search

import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.Spoken

/**
 * Sums the way they're said ("what's five plus five", "20 percent of 50", "the square root of
 * 144"), as expressions the [Calculator] reads. Only words that are part of a sum are replaced, so
 * anything else left over isn't one.
 */
internal object SpokenMath {

    private val lead = Regex("^(?:what is|what's|whats|how much is|how much are|how much's|calculate|compute|work out|solve|give me) ")
    private val ending = Regex("(?: equals?| is| makes?)(?: what| how much)?$| =$")

    /** Longest first where one contains another. */
    private val words = listOf(
        Regex("(\\d) ?(?:%|percent|per cent) (?:tip )?(?:of|on) ") to "$1% * ",
        Regex("^(\\S+) ?(?:%|percent|per cent) off(?: of)? (\\S+)$") to "$2 - $1%",
        Regex("(\\d) (?:percent|per cent)(?= |$)") to "$1%",
        Regex("(?:^|(?<= ))(?:the )?square root of ") to "sqrt ",
        Regex("(?:^|(?<= ))(?:the )?cube root of ") to "cbrt ",
        Regex("(?:^|(?<= ))half of ") to "0.5 * ",
        Regex("(?:^|(?<= ))a third of ") to "1/3 * ",
        Regex("(?:^|(?<= ))a quarter of ") to "0.25 * ",
        Regex(" squared(?= |$)") to "^2",
        Regex(" cubed(?= |$)") to "^3",
        Regex(" (?:raised )?to the power(?: of)? ") to "^",
        Regex(" factorial(?= |$)") to "!",
        Regex(" (?:multiplied by|times) ") to " * ",
        Regex(" (?:divided by|over) ") to " / ",
        Regex(" (?:plus|added to) ") to " + ",
        Regex(" (?:minus|subtract) ") to " - ",
        Regex("^(?:minus|negative) ") to "-",
    )

    /** [input] as an expression; null when it has no number, or nothing in it is said in words. */
    fun expression(input: String): String? {
        val said = CommandParser.normalize(input)
        var text = Spoken.numbers(said.replace(lead, "").replace(ending, ""))
        if (text.none { it.isDigit() }) return null
        // "nine inch nails", "two e": numbers in words alone don't make a sum.
        val spokenSum = words.any { (pattern, _) -> pattern.containsMatchIn(text) }
        if (!spokenSum && text.none { it in "+-*/^%×÷" }) return null
        // "what's 10 - 3" may say its operators either way, or both.
        for ((pattern, sign) in words) text = text.replace(pattern, sign)
        return text
    }
}
