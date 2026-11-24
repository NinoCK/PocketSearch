package com.bestassistant.skills

import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.route.Utterance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import java.time.LocalDateTime

/** Saturday 17 Oct 2026, 08:15 in the morning: the parser tests' "now". */
val MORNING: LocalDateTime = LocalDateTime.of(2026, 10, 17, 8, 15)

/**
 * Pins what [phrases] do: each is parsed to its command, served by one of [skills] (which say what
 * it is and needs as [Command]'s own flags do), and found by those skills' own matchers (asked in
 * the order of [skills]).
 */
@Suppress("UNCHECKED_CAST")
fun assertPhrases(skills: List<Skill<*>>, phrases: Map<String, Command>, now: LocalDateTime = MORNING) {
    val registry = SkillRegistry(skills)
    val matchers = skills.flatMap { it.matchers }
    for ((phrase, expected) in phrases) {
        assertEquals(phrase, expected, CommandParser.parse(phrase, now))
        val skill = registry.of(expected) as Skill<Command>
        assertEquals("$phrase: kind", kindOf(expected), skill.kind)
        assertEquals("$phrase: needs", needsOf(expected), skill.needs(expected))
        assertEquals("$phrase, by the skills' matchers", expected, matchers.firstNotNullOfOrNull { it.match(Utterance(phrase, now)) })
    }
}

/** What [Command]'s own flags say [c] is. */
private fun kindOf(c: Command): Kind = when {
    c.isInformation -> Kind.INFORMATION
    c.needsContact -> Kind.NEEDS_CONTACT
    c is Command.OpenApp -> Kind.OPEN_APP
    else -> Kind.ACTION.also { check(c.isSelfContained) }
}

/** What [Command]'s own flags (and the activity's permission check) say [c] needs. */
private fun needsOf(c: Command): Set<Requirement> = buildSet {
    if (c.needsLocation) add(Requirement.LOCATION)
    if (c.needsCalendar) add(Requirement.CALENDAR_READ)
    if (c is Command.AddEvent) add(Requirement.CALENDAR_WRITE)
    if (c.needsCallLog) add(Requirement.CALL_LOG)
    if (c is Command.Remind) add(Requirement.NOTIFICATIONS)
    if (c.usesMediaSession) add(Requirement.MEDIA_SESSION)
}

/** Near misses: [phrases] stay searches. */
fun assertSearches(vararg phrases: String, now: LocalDateTime = MORNING) {
    for (phrase in phrases) assertNull(phrase, CommandParser.parse(phrase, now))
}

/** What [skill] says once [command] has run, typed for any command it serves. */
@Suppress("UNCHECKED_CAST")
fun Skill<*>.replyTo(command: Command, contact: com.fastsearch.data.Contact? = null): String? = (this as Skill<Command>).reply(command, contact)
