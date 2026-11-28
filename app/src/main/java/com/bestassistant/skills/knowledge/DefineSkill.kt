package com.bestassistant.skills.knowledge

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.wiki.Definition
import com.bestassistant.wiki.WikipediaClient
import com.fastsearch.R
import com.fastsearch.assist.DefinitionUi
import com.fastsearch.data.Contact

/** "Define serendipity", "what does ephemeral mean": the word's senses from Wiktionary, on a card and read out. */
class DefineSkill(private val host: SkillHost) : Skill<Command.Define> {

    override val id = "define"
    override val type = Command.Define::class

    /** "dictionary" also finds [Command.Spell] ("how do you spell necessary"). */
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.dictionary)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.Define): Set<Requirement> = emptySet()

    // Shown on its card: nothing to run.
    override fun plan(c: Command.Define, contact: Contact?): Step = Step.Done(null)

    // Answered once the definition has arrived.
    override fun reply(c: Command.Define, contact: Contact?): String? = null

    override suspend fun answer(c: Command.Define): String? = fromLoaded(load(c))

    /** The definition of [c]'s word, or why there is none. */
    suspend fun load(c: Command.Define): DefinitionUi {
        val result = host.sources.definition(c.word)
        val found = result.getOrNull()
        return when {
            result.isFailure -> DefinitionUi.Unavailable
            found == null -> DefinitionUi.NotFound(c.word)
            else -> DefinitionUi.Ready(found)
        }
    }

    /** What is said for what the card shows; null while it's loading. */
    fun fromLoaded(definition: DefinitionUi): String? = when (definition) {
        is DefinitionUi.Ready -> spoken(definition.definition)
        is DefinitionUi.NotFound -> host.texts.get(R.string.say_definition_missing, definition.word)
        DefinitionUi.Unavailable -> host.texts.get(R.string.say_definition_unavailable)
        is DefinitionUi.Loading -> null
    }

    /** The first sense, and then the first of another kind of word ("as a verb: ..."). */
    private fun spoken(definition: Definition): String {
        val texts = host.texts
        val locale = texts.locale
        val first = definition.senses.first()
        val word = definition.word.replaceFirstChar { it.titlecase(locale) }
        val said = StringBuilder(
            texts.get(R.string.say_definition, word, first.partOfSpeech.lowercase(locale), WikipediaClient.spokenSummary(first.text, MAX_SENSE_CHARS)),
        )
        definition.senses.drop(1).firstOrNull { it.partOfSpeech != first.partOfSpeech }?.let { other ->
            said.append(' ').append(
                texts.get(R.string.say_definition_also, other.partOfSpeech.lowercase(locale), WikipediaClient.spokenSummary(other.text, MAX_SENSE_CHARS)),
            )
        }
        return said.toString()
    }

    private companion object {
        const val MAX_SENSE_CHARS = 200
    }
}
