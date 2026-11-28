package com.bestassistant.skills.calls

import android.content.Intent
import android.net.Uri
import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.fastsearch.R
import com.fastsearch.data.Contact

/** "Call back" (the last missed call, or the last one that came in), "redial" (the last number called). */
class CallBackSkill(private val host: SkillHost) : Skill<Command.CallBack> {

    override val id = "callBack"
    override val type = Command.CallBack::class

    // Found by "calls", which [MissedCallsSkill] names.
    override val matchers: List<Matcher> = emptyList()
    override val kind = Kind.ACTION

    override fun needs(c: Command.CallBack): Set<Requirement> = setOf(Requirement.CALL_LOG)

    /** The dialer with the number ready, saying who it is. */
    override fun plan(c: Command.CallBack, contact: Contact?): Step {
        val texts = host.texts
        val calls = host.calls
        if (!calls.canRead()) return Step.Failed(texts.get(R.string.error_call_log_permission))
        val call = (if (c.redial) calls.lastOutgoing() else calls.toCallBack())
            ?: return Step.Failed(texts.get(if (c.redial) R.string.error_no_outgoing else R.string.error_no_calls))
        return Step.Launch(
            listOf(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", call.number, null))),
            spoken = texts.get(if (c.redial) R.string.say_redial else R.string.say_call_back, call.who),
        )
    }

    // Said by [plan], which knows who it calls.
    override fun reply(c: Command.CallBack, contact: Contact?): String? = null
}
