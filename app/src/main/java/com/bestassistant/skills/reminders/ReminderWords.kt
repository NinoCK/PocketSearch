package com.bestassistant.skills.reminders

import com.bestassistant.commands.ReminderTime
import com.bestassistant.reminders.Reminder
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.spokenDuration
import com.bestassistant.speech.Person
import com.fastsearch.R
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * What reminders say: when one goes off, what is set, and the questions back when something is
 * missing. Times are the phone's clock, as they always were.
 */
class ReminderWords(private val host: SkillHost) {

    private val texts get() = host.texts

    private fun s(id: Int, vararg args: Any): String = texts.get(id, *args)

    fun notificationsOff(): String = s(R.string.error_reminder_notifications)

    fun askWhat(): String = s(R.string.ask_reminder_what)

    fun askWhen(): String = s(R.string.ask_reminder_when)

    fun noTime(): String = s(R.string.error_reminder_time)

    fun cancelled(): String = s(R.string.say_reminder_cancelled)

    /** Shown once a reminder is set [at]. */
    fun set(at: LocalDateTime): String = s(R.string.done_reminder, host.phoneClock(at.hour, at.minute))

    /** Said once a reminder about [what] (as the user said it) is set for [time], [at], asked at [now]. */
    fun setReply(what: String?, time: ReminderTime, at: LocalDateTime, now: LocalDateTime): String {
        val whenText = reminderWhen(time, at, now)
        return if (what == null) s(R.string.say_reminder_plain, whenText) else s(R.string.say_reminder, whenText, Person.second(what))
    }

    fun none(): String = s(R.string.say_no_reminders)

    /** "You have 2 reminders:" (shown), and what is said: each reminder, when and what. */
    fun upcoming(reminders: List<Reminder>, now: LocalDateTime): Pair<String, String> {
        val items = reminders.take(MAX_LISTED).map { reminder ->
            val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(reminder.at), ZoneId.systemDefault())
            val whenText = reminderWhen(null, at, now)
            reminder.text?.let { s(R.string.say_reminder_item, whenText, Person.second(it)) } ?: whenText
        }
        val count = texts.plural(R.plurals.say_reminders_count, reminders.size, reminders.size)
        return count.trimEnd(':') to "$count ${items.joinToString("; ")}."
    }

    /** After cancelling [count] reminders. */
    fun cancelledAll(count: Int): String =
        if (count == 0) none() else texts.plural(R.plurals.say_reminders_cancelled, count, count)

    /** "in 20 minutes", "today at 17:00", "tomorrow at 9:00", "on Monday at 9:00", "on 21 May at 9:00". */
    fun reminderWhen(time: ReminderTime?, at: LocalDateTime, now: LocalDateTime): String {
        if (time is ReminderTime.After && time.seconds < SECONDS_PER_DAY) {
            return s(R.string.reminder_when_in, texts.spokenDuration(time.seconds))
        }
        val clock = host.phoneClock(at.hour, at.minute)
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        return when {
            days == 0L -> s(R.string.reminder_when_today, clock)
            days == 1L -> s(R.string.reminder_when_tomorrow, clock)
            days in 2..6 -> s(R.string.reminder_when_day, texts.array(R.array.reminder_weekdays)[at.dayOfWeek.value - 1], clock)
            else -> s(R.string.reminder_when_date, at.format(DateTimeFormatter.ofPattern("d MMMM", texts.locale)), clock)
        }
    }

    private companion object {
        const val MAX_LISTED = 5
        const val SECONDS_PER_DAY = 24 * 3600
    }
}
