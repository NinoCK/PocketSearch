package com.bestassistant.skills.calls

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.PeopleMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.phone.PhoneCall
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.list
import com.bestassistant.skills.moment
import com.fastsearch.R
import com.fastsearch.assist.CallsUi
import com.fastsearch.data.Contact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** "Who called me": the missed calls from the phone's call history, by caller. */
class MissedCallsSkill(private val host: SkillHost) : Skill<Command.MissedCalls> {

    override val id = "missedCalls"
    override val type = Command.MissedCalls::class

    /** "calls" also finds [Command.CallBack] ("call back", "redial"). */
    override val matchers: List<Matcher> = listOf(PeopleMatchers.calls)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.MissedCalls): Set<Requirement> = setOf(Requirement.CALL_LOG)

    // Shown on its card: nothing to run.
    override fun plan(c: Command.MissedCalls, contact: Contact?): Step = Step.Done(null)

    // Answered once the call history has been read.
    override fun reply(c: Command.MissedCalls, contact: Contact?): String? = null

    override suspend fun answer(c: Command.MissedCalls): String? = fromLoaded(load(host.sources.canReadCalls()))

    /** The missed calls, and the last call that came in; [granted]: call-history access is allowed. */
    suspend fun load(granted: Boolean): CallsUi =
        if (!granted) CallsUi.NeedsAccess else withContext(Dispatchers.IO) { CallsUi.Ready(host.sources.missedCalls(), host.sources.lastIncoming()) }

    /** What is said for what the card shows. */
    fun fromLoaded(calls: CallsUi): String? = when (calls) {
        is CallsUi.Ready -> spoken(calls.missed, calls.last, LocalDateTime.now())
        // Just allowed: the calls are on their way.
        CallsUi.NeedsAccess -> if (host.sources.canReadCalls()) null else host.texts.get(R.string.say_calls_access)
    }

    /** "You have 3 missed calls: Alex, today at 14:05 and Mom, 2 times, last today at 9:12." */
    fun spoken(missed: List<PhoneCall>, last: PhoneCall?, now: LocalDateTime): String {
        val texts = host.texts
        if (missed.isEmpty()) {
            val lastCall = last ?: return texts.get(R.string.say_no_missed_calls)
            return texts.get(R.string.say_no_missed_calls_last, lastCall.who, texts.moment(time(lastCall.at), now))
        }
        val byCaller = missed.groupBy { it.number.filter(Char::isDigit).takeLast(9) }.values
        val items = byCaller.map { calls ->
            val latest = calls.first()
            val at = texts.moment(time(latest.at), now)
            if (calls.size == 1) texts.get(R.string.say_missed_call_item, latest.who, at) else texts.get(R.string.say_missed_call_items, latest.who, calls.size, at)
        }
        val count = texts.plural(R.plurals.say_missed_calls, missed.size, missed.size)
        return texts.get(R.string.say_missed_calls, count, texts.list(items))
    }

    private fun time(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
}
