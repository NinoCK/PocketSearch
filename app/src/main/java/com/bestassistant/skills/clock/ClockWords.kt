package com.bestassistant.skills.clock

import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.Command
import com.bestassistant.skills.Texts
import com.bestassistant.skills.duration
import com.bestassistant.skills.spokenDuration
import com.fastsearch.R
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale

/** What the clock skills show ("Alarm set for 7:30") and say ("Your alarm is set for 7:30, which is ..."), at [now]. */
class ClockWords(private val texts: Texts, private val now: () -> LocalDateTime = LocalDateTime::now) {

    private fun s(id: Int, vararg args: Any): String = texts.get(id, *args)

    fun alarmSet(c: Command.SetAlarm): String = s(R.string.done_alarm, texts.clock(c.hour, c.minute))

    fun alarmReply(c: Command.SetAlarm): String {
        val time = texts.clock(c.hour, c.minute)
        val until = untilAlarm(c.hour, c.minute)
        return if (c.label != null) s(R.string.say_alarm_label, time, c.label, until) else s(R.string.say_alarm, time, until)
    }

    fun showAlarmsReply(): String = s(R.string.say_show_alarms)

    fun timerSet(c: Command.SetTimer): String = s(R.string.done_timer, texts.duration(c.seconds))

    fun timerReply(c: Command.SetTimer): String {
        val length = texts.spokenDuration(c.seconds)
        return if (c.label != null) s(R.string.say_timer_label, length, c.label) else s(R.string.say_timer, length)
    }

    fun showTimersReply(): String = s(R.string.say_show_timers)

    /** Shown once the clock app has been asked to turn the alarm off. */
    fun dismissed(target: AlarmTarget): String = when (target) {
        AlarmTarget.Ringing -> s(R.string.done_alarm_dismissed)
        AlarmTarget.Next -> s(R.string.done_alarm_next_off)
        AlarmTarget.All -> s(R.string.done_alarms_off)
        is AlarmTarget.At -> s(R.string.done_alarm_off, alarmTime(target))
        is AlarmTarget.Labeled -> s(R.string.done_alarm_off, target.label)
    }

    fun dismissReply(target: AlarmTarget): String = when (target) {
        AlarmTarget.Ringing -> s(R.string.say_alarm_dismissed)
        AlarmTarget.Next -> s(R.string.say_alarm_next_off)
        AlarmTarget.All -> s(R.string.say_alarms_off)
        is AlarmTarget.At -> s(R.string.say_alarm_off, alarmTime(target))
        is AlarmTarget.Labeled -> s(R.string.say_alarm_off, target.label)
    }

    /** "7:00 PM", or "7:00" when the user didn't say which. */
    fun alarmTime(target: AlarmTarget.At): String =
        if (target.pm == null) String.format(Locale.ROOT, "%d:%02d", target.hour, target.minute) else texts.clock(target.hour, target.minute)

    fun snoozed(): String = s(R.string.done_snooze)

    fun snoozeReply(c: Command.SnoozeAlarm): String =
        c.minutes?.let { s(R.string.say_snooze_for, texts.spokenDuration(it * 60)) } ?: s(R.string.say_snooze)

    fun timerStopped(): String = s(R.string.done_timer_stopped)

    fun stopTimerReply(): String = s(R.string.say_timer_stopped)

    /** How long until the alarm rings: today if that time is still to come, else tomorrow. */
    private fun untilAlarm(hour: Int, minute: Int): String {
        val now = now()
        var at = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!at.isAfter(now)) at = at.plusDays(1)
        val minutes = Duration.between(now, at).toMinutes().toInt().coerceAtLeast(1)
        return texts.spokenDuration(minutes * 60)
    }
}
