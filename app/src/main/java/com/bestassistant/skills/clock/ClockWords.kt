package com.bestassistant.skills.clock

import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.Command
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.Texts
import com.bestassistant.skills.duration
import com.bestassistant.skills.list
import com.bestassistant.skills.spokenDuration
import com.fastsearch.R
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * What the clock skills show ("Alarm set for 7:30") and say ("Your alarm is set for 7:30, which is
 * ..."), at [now]. What they show has the phone's clock; what they say, the assistant language's.
 */
class ClockWords(private val host: SkillHost, private val now: () -> LocalDateTime = LocalDateTime::now) {

    private fun s(id: Int, vararg args: Any): String = host.texts.get(id, *args)

    fun alarmSet(c: Command.SetAlarm): String = s(R.string.done_alarm, host.texts.withDays(host.phoneClock(c.hour, c.minute), c))

    fun alarmReply(c: Command.SetAlarm): String {
        val time = host.texts.clock(c.hour, c.minute)
        val label = c.label
        if (c.days.isNotEmpty()) {
            val rings = host.texts.withDays(time, c)
            val set = if (label != null) s(R.string.say_alarm_days_label, rings, label) else s(R.string.say_alarm_days, rings)
            return if (c.once) "$set ${s(R.string.say_alarm_repeats)}" else set
        }
        val until = untilAlarm(c)
        return if (label != null) s(R.string.say_alarm_label, time, label, until) else s(R.string.say_alarm, time, until)
    }

    fun showAlarmsReply(): String = s(R.string.say_show_alarms)

    fun timerSet(c: Command.SetTimer): String = s(R.string.done_timer, host.texts.duration(c.seconds))

    fun timerReply(c: Command.SetTimer): String {
        val length = host.texts.spokenDuration(c.seconds)
        val label = c.label
        return if (label != null) s(R.string.say_timer_label, length, label) else s(R.string.say_timer, length)
    }

    fun showTimersReply(): String = s(R.string.say_show_timers)

    /** Shown once the clock app has been asked to turn the alarm off. */
    fun dismissed(target: AlarmTarget): String = when (target) {
        AlarmTarget.Ringing -> s(R.string.done_alarm_dismissed)
        AlarmTarget.Next -> s(R.string.done_alarm_next_off)
        AlarmTarget.All -> s(R.string.done_alarms_off)
        is AlarmTarget.At -> s(R.string.done_alarm_off, alarmTime(target, host::phoneClock))
        is AlarmTarget.Labeled -> s(R.string.done_alarm_off, target.label)
    }

    fun dismissReply(target: AlarmTarget): String = when (target) {
        AlarmTarget.Ringing -> s(R.string.say_alarm_dismissed)
        AlarmTarget.Next -> s(R.string.say_alarm_next_off)
        AlarmTarget.All -> s(R.string.say_alarms_off)
        is AlarmTarget.At -> s(R.string.say_alarm_off, alarmTime(target, host.texts::clock))
        is AlarmTarget.Labeled -> s(R.string.say_alarm_off, target.label)
    }

    fun cantTurnOff(): String = s(R.string.say_alarms_by_hand)

    fun cantSnooze(): String = s(R.string.say_snooze_by_hand)

    fun cantStopTimer(): String = s(R.string.say_timer_by_hand)

    fun snoozed(): String = s(R.string.done_snooze)

    fun snoozeReply(c: Command.SnoozeAlarm): String =
        c.minutes?.let { s(R.string.say_snooze_for, host.texts.spokenDuration(it * 60)) } ?: s(R.string.say_snooze)

    fun timerStopped(): String = s(R.string.done_timer_stopped)

    fun stopTimerReply(): String = s(R.string.say_timer_stopped)

    /** How long until the alarm rings. */
    private fun untilAlarm(c: Command.SetAlarm): String {
        val now = now()
        val minutes = Duration.between(now, c.next(now)).toMinutes().toInt().coerceAtLeast(1)
        return host.texts.spokenDuration(minutes * 60)
    }
}

/** "7:00 every Monday", "7:00 on weekdays"; only [time] for an alarm that rings once. */
fun Texts.withDays(time: String, alarm: Command.SetAlarm): String {
    val days = alarm.days.sorted()
    val weekend = days.count { it >= DayOfWeek.SATURDAY }
    return when {
        days.isEmpty() -> time
        days.size == 7 -> get(R.string.alarm_every_day, time)
        days.size == 5 && weekend == 0 -> get(R.string.alarm_weekdays, time)
        days.size == 2 && weekend == 2 -> get(R.string.alarm_weekends, time)
        else -> get(R.string.alarm_every, time, list(days.map { it.getDisplayName(TextStyle.FULL, locale) }))
    }
}

/** "7:00 PM" on [clock], or "7:00" when the user didn't say which. */
fun alarmTime(target: AlarmTarget.At, clock: (Int, Int) -> String): String =
    if (target.pm == null) String.format(Locale.ROOT, "%d:%02d", target.hour, target.minute) else clock(target.hour, target.minute)
