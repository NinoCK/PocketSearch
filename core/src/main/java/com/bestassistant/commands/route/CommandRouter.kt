package com.bestassistant.commands.route

import com.bestassistant.commands.Command
import java.time.LocalDateTime

/**
 * Turns what the user typed or said into a [Command], or null when it's an ordinary search, by
 * asking [matchers] in order: the first that accepts it decides. The order is the meaning ("play
 * music" resumes the player because the media keys come before music), so it is written down,
 * with a reason for every constraint, in one place: `MatcherOrder`.
 */
class CommandRouter(val matchers: List<Matcher>) {

    fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Command? {
        val u = utterance(input, now) ?: return null
        for (matcher in matchers) matcher.match(u)?.let { return it }
        return null
    }

    /** The ids of every matcher that accepts [input], in order, not only the first: for tests. */
    fun matching(input: String, now: LocalDateTime): List<String> {
        val u = utterance(input, now) ?: return emptyList()
        return matchers.filter { it.match(u) != null }.map { it.id }
    }

    /** Nothing, or more than anyone says to an assistant, is a search. */
    private fun utterance(input: String, now: LocalDateTime): Utterance? =
        Utterance(input, now).takeIf { it.text.isNotEmpty() && it.text.length <= MAX_LENGTH }

    private companion object {
        const val MAX_LENGTH = 160
    }
}
