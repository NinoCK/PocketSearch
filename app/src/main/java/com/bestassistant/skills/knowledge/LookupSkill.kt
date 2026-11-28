package com.bestassistant.skills.knowledge

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.wiki.WikipediaClient
import com.fastsearch.R
import com.fastsearch.assist.WikiUi
import com.fastsearch.data.Contact

/** "What is a quasar", "tell me about Lisbon": the lead of the Wikipedia article, on a card and read out. */
class LookupSkill(private val host: SkillHost) : Skill<Command.Lookup> {

    override val id = "lookup"
    override val type = Command.Lookup::class
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.lookup)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.Lookup): Set<Requirement> = emptySet()

    // Shown on its card: nothing to run.
    override fun plan(c: Command.Lookup, contact: Contact?): Step = Step.Done(null)

    // Answered once the article has arrived.
    override fun reply(c: Command.Lookup, contact: Contact?): String? = null

    override suspend fun answer(c: Command.Lookup): String? = fromLoaded(load(c))

    /** The article about [c]'s topic, or why there is none. */
    suspend fun load(c: Command.Lookup): WikiUi {
        val result = host.sources.article(c.topic)
        val article = result.getOrNull()
        return when {
            result.isFailure -> WikiUi.Unavailable
            article == null -> WikiUi.NotFound(c.topic)
            else -> WikiUi.Ready(article)
        }
    }

    /** What is said for what the card shows; null while it's loading. */
    fun fromLoaded(wiki: WikiUi): String? = when (wiki) {
        is WikiUi.Ready -> host.texts.get(R.string.say_wikipedia, WikipediaClient.spokenSummary(wiki.article.extract))
        is WikiUi.NotFound -> host.texts.get(R.string.say_wikipedia_missing, wiki.topic)
        WikiUi.Unavailable -> host.texts.get(R.string.say_wikipedia_unavailable)
        is WikiUi.Loading -> null
    }
}
