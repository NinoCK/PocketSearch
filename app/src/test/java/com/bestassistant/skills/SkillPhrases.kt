package com.bestassistant.skills

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.fastsearch.data.Contact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import java.time.LocalDateTime

/** Saturday 17 Oct 2026, 08:15 in the morning: the parser tests' "now". */
val MORNING: LocalDateTime = LocalDateTime.of(2026, 10, 17, 8, 15)

/** What requests mean with Home Assistant installed, as in the parser tests. */
val WITH_HOME_ASSISTANT = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests)))

/**
 * Pins what [phrases] do: each is understood by [router] as its command, served by one of
 * [skills], and found by those skills' own matchers (asked in the order of [skills]).
 */
fun assertPhrases(
    skills: List<Skill<*>>,
    phrases: Map<String, Command>,
    now: LocalDateTime = MORNING,
    router: CommandRouter = WITH_HOME_ASSISTANT,
) {
    val registry = SkillRegistry(skills)
    val matchers = skills.flatMap { it.matchers }
    for ((phrase, expected) in phrases) {
        assertEquals(phrase, expected, router.parse(phrase, now))
        assertEquals(phrase, expected.javaClass, registry.of(expected).type.java)
        assertEquals("$phrase, by the skills' matchers", expected, matchers.firstNotNullOfOrNull { it.match(Utterance(phrase, now)) })
    }
}

/** Near misses: [phrases] stay searches. */
fun assertSearches(vararg phrases: String, now: LocalDateTime = MORNING, router: CommandRouter = WITH_HOME_ASSISTANT) {
    for (phrase in phrases) assertNull(phrase, router.parse(phrase, now))
}

/** What [this] skill says once [command] has run, typed for any command it serves. */
@Suppress("UNCHECKED_CAST")
fun Skill<*>.replyTo(command: Command, contact: Contact? = null): String? = (this as Skill<Command>).reply(command, contact)
