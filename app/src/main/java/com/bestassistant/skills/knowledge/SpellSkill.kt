package com.bestassistant.skills.knowledge

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.fastsearch.R
import com.fastsearch.data.Contact

/** "How do you spell necessary": the word letter by letter, on screen and read out. */
class SpellSkill(private val host: SkillHost) : Skill<Command.Spell> {

    override val id = "spell"
    override val type = Command.Spell::class

    // Found by "dictionary", which [DefineSkill] names.
    override val matchers: List<Matcher> = emptyList()
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.Spell): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.Spell, contact: Contact?): Step = Step.Done(null)

    /** "Necessary is spelled: N, E, C, E, S, S, A, R, Y." */
    override fun reply(c: Command.Spell, contact: Contact?): String =
        host.texts.get(R.string.say_spelling, c.word.replaceFirstChar { it.titlecase(host.texts.locale) }, spelledOut(c.word))

    /** Letters to read out one by one, words apart. */
    fun spelledOut(word: String): String = word.trim().split(Regex("\\s+")).joinToString(". ") { part ->
        part.mapNotNull { c ->
            when {
                c.isLetterOrDigit() -> c.uppercaseChar().toString()
                c == '-' -> host.texts.get(R.string.spell_hyphen)
                c == '\'' -> host.texts.get(R.string.spell_apostrophe)
                else -> null
            }
        }.joinToString(", ")
    }
}
