package com.bestassistant.skills.reminders

import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.match.ReminderMatchers
import com.bestassistant.integration.Step
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.isCancel
import com.bestassistant.skills.skillOf
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Reminders: a notification at a time, with what the user asked to be reminded of. What they
 * say depends on what was set or found, so their steps say it.
 */
class ReminderSkills(private val host: SkillHost, private val now: () -> LocalDateTime = LocalDateTime::now) {

    val words = ReminderWords(host)

    private val reminders get() = host.reminders
    private val locale get() = host.texts.locale

    val remind = skillOf<Command.Remind>(
        "remind",
        matchers = listOf(ReminderMatchers.reminder),
        needs = setOf(Requirement.NOTIFICATIONS),
    ) { c, _ -> remind(c) }

    val showReminders = skillOf<Command.ShowReminders>("show_reminders") { _, _ ->
        val upcoming = reminders.upcoming()
        if (upcoming.isEmpty()) {
            words.none().let { Step.Done(it, spoken = it) }
        } else {
            val (shown, said) = words.upcoming(upcoming, now())
            Step.Done(shown, spoken = said)
        }
    }

    val cancelReminders = skillOf<Command.CancelReminders>("cancel_reminders") { _, _ ->
        val said = words.cancelledAll(reminders.cancelAll())
        Step.Done(said, spoken = said)
    }

    val all: List<Skill<*>> = listOf(remind, showReminders, cancelReminders)

    /**
     * Sets the reminder, or asks what's missing: "When should I remind you?" (and, for a bare
     * "remind me", what about first). The answer is read the way the whole request would be.
     */
    private fun remind(command: Command.Remind): Step {
        if (!reminders.canNotify()) return Step.Failed(words.notificationsOff())
        val what = command.what
        val time = command.time ?: return if (what == null) {
            Step.Ask(words.askWhat()) { answer ->
                if (isCancel(answer, locale)) cancelled() else remind(CommandParser.reminderAbout(answer))
            }
        } else {
            Step.Ask(words.askWhen()) { answer ->
                val at = CommandParser.reminderTime(answer)
                when {
                    at != null -> remind(Command.Remind(what, at))
                    isCancel(answer, locale) -> cancelled()
                    // A new request instead of an answer.
                    host.parse(answer) != null -> null
                    else -> Step.Failed(words.noTime())
                }
            }
        }
        val now = now()
        val at = time.resolve(now)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        reminders.add(millis, what?.replaceFirstChar { it.titlecase(locale) })
        return Step.Done(words.set(at), spoken = words.setReply(what, time, at, now))
    }

    private fun cancelled(): Step = words.cancelled().let { Step.Done(it, spoken = it) }
}
