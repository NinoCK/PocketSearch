package com.bestassistant.speech

import android.content.Context
import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.Command
import com.bestassistant.commands.MediaAction
import com.bestassistant.device.Battery
import com.bestassistant.phone.PhoneCall
import java.time.temporal.ChronoUnit
import com.bestassistant.commands.SavedPlace
import com.bestassistant.commands.SettingsPanel
import com.bestassistant.commands.Switch
import com.bestassistant.commands.VolumeChange
import com.bestassistant.device.TimeText
import com.bestassistant.media.MediaControl
import com.bestassistant.namedays.NameDayCalendar
import com.fastsearch.R
import com.fastsearch.data.Contact
import com.fastsearch.search.Calculator
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * What the assistant says back. Every reply is a fixed sentence template filled in with the
 * facts at hand, so the same request always gets the same kind of answer: no generated text.
 */
class Responder(private val strings: () -> Context, private val media: MediaControl) {

    /** Resources in the assistant's language. */
    private val context: Context get() = strings()

    private fun s(id: Int, vararg args: Any): String = context.getString(id, *args)

    /** The reply for a command that has just run. */
    fun forCommand(command: Command, contact: Contact? = null, torchOn: Boolean = false): String? = when (command) {
        is Command.SetAlarm -> {
            val time = TimeText.clock(context, command.hour, command.minute)
            val until = untilAlarm(command.hour, command.minute)
            if (command.label != null) s(R.string.say_alarm_label, time, command.label, until) else s(R.string.say_alarm, time, until)
        }
        Command.ShowAlarms -> s(R.string.say_show_alarms)
        is Command.SetTimer -> {
            val length = TimeText.spokenDuration(context, command.seconds)
            if (command.label != null) s(R.string.say_timer_label, length, command.label) else s(R.string.say_timer, length)
        }
        Command.ShowTimers -> s(R.string.say_show_timers)
        is Command.DismissAlarm -> when (val target = command.target) {
            AlarmTarget.Ringing -> s(R.string.say_alarm_dismissed)
            AlarmTarget.Next -> s(R.string.say_alarm_next_off)
            AlarmTarget.All -> s(R.string.say_alarms_off)
            is AlarmTarget.At -> s(
                R.string.say_alarm_off,
                if (target.pm == null) String.format(Locale.ROOT, "%d:%02d", target.hour, target.minute) else TimeText.clock(context, target.hour, target.minute),
            )
            is AlarmTarget.Labeled -> s(R.string.say_alarm_off, target.label)
        }
        is Command.SnoozeAlarm -> command.minutes?.let { s(R.string.say_snooze_for, TimeText.spokenDuration(context, it * 60)) } ?: s(R.string.say_snooze)
        Command.StopTimer -> s(R.string.say_timer_stopped)
        is Command.Battery -> forBattery(command)
        // Said by the runner, which knows what came up, what it set and who it calls.
        is Command.AddEvent, is Command.Brightness, is Command.Ringer, is Command.CallBack, is Command.Routine -> null
        // Answered once their data arrives.
        is Command.Agenda, Command.NextEvent, Command.MissedCalls -> null
        is Command.Flashlight -> s(if (torchOn) R.string.say_torch_on else R.string.say_torch_off)
        is Command.Volume -> when (val change = command.change) {
            VolumeChange.Up -> s(R.string.say_volume_up)
            VolumeChange.Down -> s(R.string.say_volume_down)
            VolumeChange.Mute -> s(R.string.say_mute)
            VolumeChange.Unmute -> s(R.string.say_unmute)
            is VolumeChange.Set -> s(R.string.say_volume_set, change.percent)
        }
        is Command.Media -> s(
            when (command.action) {
                MediaAction.PLAY -> R.string.say_play
                MediaAction.PAUSE -> R.string.say_pause
                MediaAction.NEXT -> R.string.say_next
                MediaAction.PREVIOUS -> R.string.say_previous
            },
        )
        is Command.PlayMusic -> {
            val what = titleCase(command.query)
            if (command.app != null) s(R.string.say_play_music_app, what, command.app.label) else s(R.string.say_play_music, what)
        }
        Command.NowPlaying -> {
            val playing = media.nowPlaying()
            when {
                playing == null -> s(R.string.say_nothing_playing)
                playing.artist != null -> s(R.string.say_now_playing_artist, playing.title, playing.artist)
                else -> s(R.string.say_now_playing, playing.title)
            }
        }
        Command.LikeSong -> s(R.string.say_liked)
        is Command.Shuffle -> s(if (command.on) R.string.say_shuffle_on else R.string.say_shuffle_off)
        is Command.Repeat -> s(if (command.on) R.string.say_repeat_on else R.string.say_repeat_off)
        is Command.Navigate -> when {
            command.map -> s(R.string.say_map, command.destination)
            command.place == SavedPlace.HOME -> s(R.string.say_navigate_home)
            command.place == SavedPlace.WORK -> s(R.string.say_navigate_work)
            else -> s(R.string.say_navigate, command.destination)
        }
        is Command.WebSearch -> s(R.string.say_search, command.query)
        is Command.YouTubeSearch -> s(R.string.say_youtube, command.query)
        // Said by the runner, which knows the time it set and what it found.
        is Command.Remind, Command.ShowReminders, Command.CancelReminders, Command.SaveParking -> null
        is Command.FindCar -> s(R.string.say_find_car, "")
        is Command.ShareLocation -> s(R.string.say_share_location, contact?.name ?: command.who)
        is Command.NameDays -> forNameDays(command.date)
        is Command.NameDay -> forNameDay(command.name)
        is Command.Integration -> null // integrations answer for themselves
        is Command.Camera -> s(if (command.video) R.string.say_video else R.string.say_photo)
        is Command.OpenPanel -> {
            val name = context.getString(panelName(command.panel))
            when (command.requested) {
                Switch.ON -> s(R.string.say_panel_on, name)
                Switch.OFF -> s(R.string.say_panel_off, name)
                else -> s(R.string.say_panel, name)
            }
        }
        is Command.DialNumber -> s(R.string.say_dial, command.number.toCharArray().joinToString(" "))
        is Command.Call -> s(R.string.say_call, contact?.name ?: command.who)
        is Command.Message -> {
            val name = contact?.name ?: command.who
            if (command.body != null) s(R.string.say_message_body, name, command.body) else s(R.string.say_message, name)
        }
        is Command.OpenApp -> s(R.string.say_open_app, command.name)
        else -> error("${command::class.java.simpleName} is answered by its skill")
    }

    fun forApp(label: String) = s(R.string.say_open_app, label)

    fun forCalculation(result: Calculator.Result) = s(R.string.say_calculation, result.formatted)

    fun forNothing(query: String) = s(R.string.say_nothing, query)

    fun forNoApp(name: String) = s(R.string.say_no_app, name)

    fun forFailure(message: String) = message

    // region Name days

    /** "Today's name days: Konstantinos, Konstantina and Eleni." */
    fun forNameDays(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val names = NameDayCalendar.on(date).map { nameShown(it.name) }
        val day = dayName(date, today, capital = true)
        return if (names.isEmpty()) s(R.string.say_nameday_none, day) else s(R.string.say_namedays, day, list(names))
    }

    /** "Eleni's name day is on 21 May." */
    fun forNameDay(name: String, today: LocalDate = LocalDate.now()): String {
        val found = NameDayCalendar.find(name) ?: return s(R.string.say_nameday_unknown, name)
        val dates = NameDayCalendar.next(found, today)
        val shown = nameShown(found.name)
        return when {
            dates.isEmpty() -> s(R.string.say_nameday_unknown, name)
            dates.first() == today -> s(R.string.say_nameday_today, shown)
            else -> s(R.string.say_nameday, shown, list(dates.map { dayName(it, today, capital = false) }))
        }
    }

    /** Greek names in Latin letters. */
    fun nameShown(name: String): String =
        NameDayCalendar.latin(name).replaceFirstChar { it.titlecase(Locale.ROOT) }

    /** "today", "tomorrow", or "on 21 May". */
    fun dayName(date: LocalDate, today: LocalDate, capital: Boolean): String {
        val text = when (date) {
            today -> s(R.string.nameday_today)
            today.plusDays(1) -> s(R.string.nameday_tomorrow)
            else -> s(R.string.nameday_on, date.format(DateTimeFormatter.ofPattern("d MMMM", context.resources.configuration.locales[0])))
        }
        return if (capital) text.replaceFirstChar { it.titlecase(Locale.getDefault()) } else text
    }

    // endregion

    // region Battery, dates

    fun forBattery(command: Command.Battery): String {
        val state = Battery.read(context) ?: return s(R.string.say_battery_unknown)
        val untilFull = state.minutesToFull?.let { TimeText.spokenDuration(context, it * 60) }
        return when {
            state.full -> s(R.string.say_battery_full)
            state.charging && untilFull != null -> s(R.string.say_battery_charging_until, state.percent, untilFull)
            state.charging -> s(R.string.say_battery_charging, state.percent)
            command.charging -> s(R.string.say_battery_not_charging, state.percent)
            state.percent <= LOW_BATTERY -> s(R.string.say_battery_low, state.percent)
            else -> s(R.string.say_battery, state.percent)
        }
    }

    /** "Friday, 25 December", with the year when it isn't this one. */
    fun longDate(date: LocalDate, today: LocalDate = LocalDate.now()): String =
        date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy", locale()))

    /** "25 December", with the year when it isn't this one. */
    fun shortDate(date: LocalDate, today: LocalDate = LocalDate.now()): String =
        date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy", locale()))

    // endregion

    // region Calendar and calls

    fun forCalendarNeedsAccess() = s(R.string.say_calendar_access)
    fun forCallsNeedAccess() = s(R.string.say_calls_access)

    /** "Today you have 2 events: Dentist at 10:00, and Lunch with Alex at 13:00." */
    fun forAgenda(command: Command.Agenda, events: List<CalendarEvent>, today: LocalDate = LocalDate.now()): String {
        val span = agendaSpan(command, today)
        if (events.isEmpty()) return s(R.string.say_agenda_empty, span)
        val manyDays = command.days > 1
        val items = events.take(MAX_EVENTS).map { event ->
            val day = if (manyDays) agendaDay(event.day, today) + ", " else ""
            day + if (event.allDay) s(R.string.say_event_all_day, event.title) else s(R.string.say_event_at, event.title, TimeText.clock(context, event.start!!.hour, event.start.minute))
        }
        val more = (events.size - MAX_EVENTS).takeIf { it > 0 }?.let { s(R.string.say_agenda_more, it) }
        val count = context.resources.getQuantityString(R.plurals.say_events, events.size, events.size)
        return listOfNotNull(s(R.string.say_agenda, span.replaceFirstChar { it.titlecase(locale()) }, count, list(items)), more).joinToString(" ")
    }

    /** "today", "tomorrow", "on Friday", "this week", "on 3 March". */
    private fun agendaSpan(command: Command.Agenda, today: LocalDate): String = when {
        command.days == 1 -> agendaDay(command.from, today)
        command.from.dayOfWeek == java.time.DayOfWeek.SATURDAY && command.days == 2 -> s(R.string.agenda_weekend)
        command.from == today && command.days == COMING_DAYS -> s(R.string.agenda_coming_days)
        command.from == today -> s(R.string.agenda_this_week)
        else -> s(R.string.agenda_next_week)
    }

    private fun agendaDay(date: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days == 0L -> s(R.string.day_today)
            days == 1L -> s(R.string.day_tomorrow)
            days == -1L -> s(R.string.day_yesterday)
            days in 2..6 -> s(R.string.day_on, date.dayOfWeek.getDisplayName(TextStyle.FULL, locale()))
            else -> s(R.string.day_on, shortDate(date, today))
        }
    }

    /** "Your next event is Dentist, tomorrow at 15:00, at Smile Clinic." */
    fun forNextEvent(event: CalendarEvent?, now: LocalDateTime = LocalDateTime.now()): String {
        val start = event?.start ?: return s(R.string.say_next_event_none)
        val whenText = moment(start, now)
        return if (event.location != null) s(R.string.say_next_event_at, event.title, whenText, event.location) else s(R.string.say_next_event, event.title, whenText)
    }

    /** "You have 2 missed calls: Alex at 14:05, and Mom, 3 times, last at 9:12." */
    fun forMissedCalls(missed: List<PhoneCall>, last: PhoneCall?, now: LocalDateTime = LocalDateTime.now()): String {
        if (missed.isEmpty()) {
            val lastCall = last ?: return s(R.string.say_no_missed_calls)
            return s(R.string.say_no_missed_calls_last, lastCall.who, moment(time(lastCall.at), now))
        }
        val byCaller = missed.groupBy { it.number.filter(Char::isDigit).takeLast(9) }.values
        val items = byCaller.map { calls ->
            val latest = calls.first()
            val at = moment(time(latest.at), now)
            if (calls.size == 1) s(R.string.say_missed_call_item, latest.who, at) else s(R.string.say_missed_call_items, latest.who, calls.size, at)
        }
        val count = context.resources.getQuantityString(R.plurals.say_missed_calls, missed.size, missed.size)
        return s(R.string.say_missed_calls, count, list(items))
    }

    private fun time(millis: Long): LocalDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneId.systemDefault())

    /** "today at 15:00", "yesterday at 9:12", "on Monday at 10:00", "on 3 March at 10:00". */
    fun moment(at: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String {
        val clock = TimeText.clock(context, at.hour, at.minute)
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        return when {
            days == 0L -> s(R.string.moment_today, clock)
            days == 1L -> s(R.string.moment_tomorrow, clock)
            days == -1L -> s(R.string.moment_yesterday, clock)
            days in -6..6 -> s(R.string.moment_day, at.dayOfWeek.getDisplayName(TextStyle.FULL, locale()), clock)
            else -> s(R.string.moment_date, shortDate(at.toLocalDate(), now.toLocalDate()), clock)
        }
    }

    // endregion

    private fun locale(): Locale = context.resources.configuration.locales[0]

    private fun untilAlarm(hour: Int, minute: Int): String {
        val now = LocalDateTime.now()
        var at = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!at.isAfter(now)) at = at.plusDays(1)
        val minutes = Duration.between(now, at).toMinutes().toInt().coerceAtLeast(1)
        return TimeText.spokenDuration(context, minutes * 60)
    }

    private fun list(items: List<String>): String = when (items.size) {
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " ${context.getString(R.string.say_and)} " + items.last()
    }

    private fun titleCase(text: String) = text.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.getDefault()) } }

    private fun panelName(panel: SettingsPanel): Int = when (panel) {
        SettingsPanel.WIFI -> R.string.panel_wifi
        SettingsPanel.BLUETOOTH -> R.string.panel_bluetooth
        SettingsPanel.INTERNET -> R.string.panel_internet
        SettingsPanel.AIRPLANE -> R.string.panel_airplane
        SettingsPanel.NFC -> R.string.panel_nfc
        SettingsPanel.HOTSPOT -> R.string.panel_hotspot
        SettingsPanel.VOLUME -> R.string.panel_volume
        SettingsPanel.BATTERY -> R.string.panel_battery
        SettingsPanel.DISPLAY -> R.string.panel_display
        SettingsPanel.LOCATION -> R.string.panel_location
        SettingsPanel.DND -> R.string.panel_dnd
    }

    private companion object {
        const val LOW_BATTERY = 15
        const val MAX_EVENTS = 8

        /** "The next few days" (see CommandParser). */
        const val COMING_DAYS = 3
    }
}
