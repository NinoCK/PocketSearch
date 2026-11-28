package com.bestassistant.skills.facts

import com.bestassistant.commands.ChanceKind
import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.list
import com.fastsearch.R
import com.fastsearch.data.Contact
import kotlin.random.Random

/** "Flip a coin", "roll two dice", "pick a number from 1 to 10": decided by [random] when it runs. */
class ChanceSkill(private val host: SkillHost, private val random: Random = Random.Default) : Skill<Command.Chance> {

    override val id = "chance"
    override val type = Command.Chance::class
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.chance)
    override val kind = Kind.ACTION

    override fun needs(c: Command.Chance): Set<Requirement> = emptySet()

    /** What came up: shown ("3 + 5 = 8") and said ("You rolled 3 and 5, for a total of 8."). */
    override fun plan(c: Command.Chance, contact: Contact?): Step {
        val texts = host.texts
        val (shown, said) = when (val kind = c.kind) {
            ChanceKind.Coin -> {
                val heads = random.nextBoolean()
                texts.get(if (heads) R.string.coin_heads else R.string.coin_tails) to texts.get(if (heads) R.string.say_coin_heads else R.string.say_coin_tails)
            }
            is ChanceKind.Dice -> {
                val rolls = List(kind.count) { random.nextInt(1, kind.sides + 1) }
                val total = rolls.sum()
                val shown = if (rolls.size == 1) "$total" else rolls.joinToString(" + ") + " = $total"
                shown to if (rolls.size == 1) {
                    texts.get(R.string.say_dice, total)
                } else {
                    texts.get(R.string.say_dice_many, texts.list(rolls.map(Int::toString)), total)
                }
            }
            is ChanceKind.Number -> {
                val number = random.nextInt(kind.min, kind.max + 1)
                "$number" to texts.get(R.string.say_number, number)
            }
        }
        return Step.Done(shown, spoken = said)
    }

    // Said by [plan], which knows what came up.
    override fun reply(c: Command.Chance, contact: Contact?): String? = null
}
