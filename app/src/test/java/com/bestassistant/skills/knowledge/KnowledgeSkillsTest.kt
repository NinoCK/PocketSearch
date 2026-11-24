package com.bestassistant.skills.knowledge

import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.skills.FakeHost
import com.bestassistant.wiki.Article
import com.bestassistant.wiki.Definition
import com.bestassistant.wiki.Sense
import com.fastsearch.assist.DefinitionUi
import com.fastsearch.assist.WikiUi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/** Wikipedia, Wiktionary and spelling: what finds them, and what PocketSearch says. */
class KnowledgeSkillsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)
    private val host = FakeHost()
    private val lookup = LookupSkill(host)
    private val define = DefineSkill(host)
    private val spell = SpellSkill(host)

    private fun parse(text: String) = CommandParser.parse(text, morning)

    @Before
    fun installHomeAssistant() {
        CommandParser.integrations = listOf(CommandParser.Installed(HomeAssistantIntegration.ID, HomeRequests))
    }

    @After
    fun uninstall() {
        CommandParser.integrations = emptyList()
    }

    @Test
    fun phrases() {
        assertEquals(Command.Lookup("quasar"), parse("what is a quasar?"))
        assertEquals(Command.Lookup("ada lovelace"), parse("Who was Ada Lovelace"))
        assertEquals(Command.Lookup("eiffel tower"), parse("what's the eiffel tower"))
        assertEquals(Command.Lookup("capital of australia"), parse("what is the capital of Australia"))
        assertEquals(Command.Lookup("lisbon"), parse("tell me about Lisbon"))
        assertEquals(Command.Lookup("theory of relativity"), parse("tell me about the theory of relativity"))
        assertEquals(Command.Lookup("black holes"), parse("black holes wikipedia"))
        assertEquals(Command.Lookup("quasar"), parse("search wikipedia for quasar"))
        assertEquals(Command.Lookup("quasar"), parse("look up quasar"))
        assertEquals(Command.Define("serendipity"), parse("define serendipity"))
        assertEquals(Command.Define("serendipity"), parse("what does serendipity mean"))
        assertEquals(Command.Define("ubiquitous"), parse("what's the meaning of ubiquitous"))
        assertEquals(Command.Define("ephemeral"), parse("ephemeral definition"))
        assertEquals(Command.Spell("necessary"), parse("how do you spell necessary"))
        assertEquals(Command.Spell("rhythm"), parse("spell rhythm"))
        assertEquals(Command.Spell("accommodate"), parse("how is accommodate spelled"))
        // Longer phrases are still topics for Wikipedia.
        assertEquals(Command.Lookup("history of the roman empire"), parse("define the history of the roman empire"))
    }

    @Test
    fun theSkillsNameTheirMatchers() {
        assertEquals(listOf("lookup"), lookup.matchers.map { it.id })
        assertEquals(listOf("dictionary"), define.matchers.map { it.id })
        assertEquals(emptyList<String>(), spell.matchers.map { it.id })
        assertEquals(Command.Lookup("quasar"), lookup.matchers.single().match(Utterance("what is a quasar?", morning)))
        val dictionary = define.matchers.single()
        assertEquals(Command.Define("serendipity"), dictionary.match(Utterance("define serendipity", morning)))
        assertEquals(Command.Spell("rhythm"), dictionary.match(Utterance("spell rhythm", morning)))
        assertNull(dictionary.match(Utterance("what is a quasar", morning)))
    }

    @Test
    fun wikipediaReplies() {
        val article = Article(
            title = "Ada Lovelace",
            description = "English mathematician",
            extract = "Ada Lovelace (1815–1852) was an English mathematician. She wrote the first program.",
            imageUrl = null,
            pageUrl = null,
        )
        assertEquals(
            "According to Wikipedia: Ada Lovelace was an English mathematician. She wrote the first program.",
            lookup.fromLoaded(WikiUi.Ready(article)),
        )
        assertEquals("My search of Wikipedia found nothing about atlantis.", lookup.fromLoaded(WikiUi.NotFound("atlantis")))
        assertEquals("I am unable to reach Wikipedia at the moment.", lookup.fromLoaded(WikiUi.Unavailable))
        assertNull(lookup.fromLoaded(WikiUi.Loading("ada")))
    }

    @Test
    fun definitionReplies() {
        val serendipity = Definition(
            word = "serendipity",
            senses = listOf(
                Sense("Noun", "The faculty of making fortunate discoveries by accident."),
                Sense("Noun", "An instance of this."),
                Sense("Adjective", "Serendipitous."),
            ),
            pageUrl = "https://en.wiktionary.org/wiki/serendipity",
        )
        assertEquals(
            "Serendipity, noun: The faculty of making fortunate discoveries by accident. Also, adjective: Serendipitous.",
            define.fromLoaded(DefinitionUi.Ready(serendipity)),
        )
        assertEquals("Wiktionary has no entry for qwzx.", define.fromLoaded(DefinitionUi.NotFound("qwzx")))
        assertEquals("I am unable to reach Wiktionary at the moment.", define.fromLoaded(DefinitionUi.Unavailable))
        assertNull(define.fromLoaded(DefinitionUi.Loading("qwzx")))
    }

    @Test
    fun spellingReplies() {
        assertEquals("Necessary is spelled: N, E, C, E, S, S, A, R, Y.", spell.reply(Command.Spell("necessary"), null))
        assertEquals(
            "Mother-in-law is spelled: M, O, T, H, E, R, hyphen, I, N, hyphen, L, A, W.",
            spell.reply(Command.Spell("mother-in-law"), null),
        )
        assertEquals("Ice cream is spelled: I, C, E. C, R, E, A, M.", spell.reply(Command.Spell("ice cream"), null))
    }

    @Test
    fun answersRunNothing() {
        assertNull((lookup.plan(Command.Lookup("quasar"), null) as Step.Done).confirmation)
        assertNull((define.plan(Command.Define("serendipity"), null) as Step.Done).confirmation)
        assertNull((spell.plan(Command.Spell("rhythm"), null) as Step.Done).confirmation)
        assertNull(lookup.reply(Command.Lookup("quasar"), null))
        assertNull(define.reply(Command.Define("serendipity"), null))
    }
}
