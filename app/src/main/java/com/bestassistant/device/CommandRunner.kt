package com.bestassistant.device

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.bestassistant.calendar.CalendarStore
import com.bestassistant.commands.ChanceKind
import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.EventTime
import com.bestassistant.commands.NavigationApp
import com.bestassistant.phone.CallHistory
import com.bestassistant.commands.ReminderTime
import com.bestassistant.commands.SavedPlace
import com.bestassistant.commands.MusicApp
import com.bestassistant.integration.Step
import com.bestassistant.integrations.Integrations
import com.bestassistant.parking.Parking
import com.bestassistant.reminders.Reminders
import com.bestassistant.speech.Person
import com.bestassistant.weather.DeviceLocation
import com.fastsearch.R
import com.fastsearch.data.AppSettings
import com.fastsearch.data.Contact
import com.fastsearch.data.NavigationChoice
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Runs commands with public platform APIs only: intents that the clock, camera, maps and
 * dialer apps understand, CameraManager for the torch, and AudioManager for volume and media.
 * No root. Requests for an integration ("turn on the kitchen light") are run by that integration.
 */
class CommandRunner(
    private val context: Context,
    /** Resources in the assistant's language. */
    private val strings: () -> Context,
    private val settings: () -> AppSettings,
    private val integrations: Integrations,
    private val location: DeviceLocation,
    private val reminders: Reminders,
    private val parking: Parking,
    private val calendar: CalendarStore,
    private val calls: CallHistory,
) {

    private fun s(id: Int, vararg args: Any): String = strings().getString(id, *args)

    fun plan(command: Command, contact: Contact? = null): Step = when (command) {
        is Command.Chance -> chance(command.kind)
        is Command.AddEvent -> addEvent(command)
        is Command.CallBack -> callBack(command)
        // Run by the overlay, step by step.
        is Command.Routine -> Step.Done(null)
        is Command.Navigate -> navigate(command)
        is Command.WebSearch -> Step.Launch(
            listOf(Intent(Intent.ACTION_VIEW, Uri.parse(settings().engine.searchUrl(command.query))).addCategory(Intent.CATEGORY_BROWSABLE)),
        )
        is Command.YouTubeSearch -> Step.Launch(youTubeSearch(command.query))
        is Command.Remind -> remind(command)
        Command.ShowReminders -> showReminders()
        Command.CancelReminders -> {
            val count = reminders.cancelAll()
            val said = if (count == 0) s(R.string.say_no_reminders) else strings().resources.getQuantityString(R.plurals.say_reminders_cancelled, count, count)
            Step.Done(said, spoken = said)
        }
        Command.SaveParking -> if (location.hasPermission()) Step.Remote { saveParking() } else Step.Failed(s(R.string.error_location_permission))
        is Command.FindCar -> findCar(command)
        is Command.ShareLocation -> {
            val number = contact?.number
            when {
                contact == null || number == null -> Step.Failed(s(R.string.error_no_number))
                !location.hasPermission() -> Step.Failed(s(R.string.error_location_permission))
                else -> Step.Remote { shareLocation(contact.name, number) }
            }
        }
        is Command.Integration -> integrations[command.integration]?.plan(command.request) ?: Step.Failed(s(R.string.error_integration_removed))
        is Command.DialNumber -> Step.Launch(listOf(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", command.number, null))))
        is Command.Call -> contact?.number?.let { number ->
            Step.Launch(listOf(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))))
        } ?: Step.Failed(s(R.string.error_no_number))
        is Command.Message -> contact?.number?.let { number ->
            Step.Launch(
                listOf(
                    Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
                        .apply { command.body?.let { putExtra("sms_body", it) } },
                ),
            )
        } ?: Step.Failed(s(R.string.error_no_number))
        // Shown inline or launched as an app result: nothing to run here.
        is Command.OpenApp, is Command.Weather, is Command.Clock, is Command.Convert, is Command.Lookup,
        is Command.NameDays, is Command.NameDay, is Command.DaysUntil, is Command.WhatDay,
        is Command.Currency, is Command.Define, is Command.Spell, is Command.Agenda, Command.NextEvent, Command.MissedCalls,
        -> Step.Done(null)
        // Planned by their skills.
        else -> error("${command::class.simpleName} is planned by its skill")
    }

    // region Chance

    private fun chance(kind: ChanceKind): Step {
        val random = kotlin.random.Random.Default
        val (shown, said) = when (kind) {
            ChanceKind.Coin -> {
                val heads = random.nextBoolean()
                s(if (heads) R.string.coin_heads else R.string.coin_tails) to s(if (heads) R.string.say_coin_heads else R.string.say_coin_tails)
            }
            is ChanceKind.Dice -> {
                val rolls = List(kind.count) { random.nextInt(1, kind.sides + 1) }
                val total = rolls.sum()
                val shown = if (rolls.size == 1) "$total" else rolls.joinToString(" + ") + " = $total"
                shown to if (rolls.size == 1) {
                    s(R.string.say_dice, total)
                } else {
                    s(R.string.say_dice_many, list(rolls.map(Int::toString)), total)
                }
            }
            is ChanceKind.Number -> {
                val number = random.nextInt(kind.min, kind.max + 1)
                "$number" to s(R.string.say_number, number)
            }
        }
        return Step.Done(shown, spoken = said)
    }

    private fun list(items: List<String>): String =
        if (items.size == 1) items[0] else items.dropLast(1).joinToString(", ") + " ${s(R.string.say_and)} " + items.last()

    // endregion

    // region Calendar and calls

    /**
     * Adds the event to the user's main calendar, or asks what's missing ("What is it called?",
     * "When is it?"). Without calendar access, the calendar app's own new-event screen opens filled in.
     */
    private fun addEvent(command: Command.AddEvent): Step {
        val title = command.title ?: return Step.Ask(s(R.string.ask_event_what)) { answer ->
            when {
                isCancel(answer) -> cancelledEvent()
                else -> addEvent(command.copy(title = answer.trim().replaceFirstChar { it.titlecase(locale()) }))
            }
        }
        val time = command.time ?: return Step.Ask(s(R.string.ask_event_when)) { answer ->
            val at = CommandParser.eventTime(answer)
            when {
                at != null -> addEvent(command.copy(time = at))
                isCancel(answer) -> cancelledEvent()
                CommandParser.parse(answer) != null -> null
                else -> Step.Failed(s(R.string.error_event_time))
            }
        }
        val minutes = command.minutes ?: DEFAULT_EVENT_MINUTES
        val start = (time as? EventTime.At)?.let { it.date.atTime(it.hour, it.minute) }
        val day = (time as? EventTime.AllDay)?.date
        val whenText = eventWhen(time)
        if (!calendar.canWrite()) {
            return Step.Launch(listOf(calendar.insertIntent(title, start, day, minutes)), spoken = s(R.string.say_event_editor, title, whenText))
        }
        calendar.add(title, start, day, minutes)
            ?: return Step.Launch(listOf(calendar.insertIntent(title, start, day, minutes)), spoken = s(R.string.say_event_editor, title, whenText))
        return Step.Done(s(R.string.done_event, title), spoken = s(R.string.say_event_added, title, whenText))
    }

    private fun cancelledEvent(): Step = s(R.string.say_event_cancelled).let { Step.Done(it, spoken = it) }

    /** "tomorrow at 15:00", "on Friday", "on 3 March at 10:00". */
    fun eventWhen(time: EventTime): String {
        val now = LocalDateTime.now()
        return when (time) {
            is EventTime.At -> reminderWhen(null, time.date.atTime(time.hour, time.minute), now)
            is EventTime.AllDay -> {
                val days = ChronoUnit.DAYS.between(now.toLocalDate(), time.date)
                when {
                    days == 0L -> s(R.string.day_today)
                    days == 1L -> s(R.string.day_tomorrow)
                    days in 2..6 -> s(R.string.day_on, strings().resources.getStringArray(R.array.reminder_weekdays)[time.date.dayOfWeek.value - 1])
                    else -> s(R.string.day_on, time.date.format(DateTimeFormatter.ofPattern("d MMMM", locale())))
                }
            }
        }
    }

    /** Dials the last missed call (or the last one that came in), or with "redial" the last number called. */
    private fun callBack(command: Command.CallBack): Step {
        if (!calls.canRead()) return Step.Failed(s(R.string.error_call_log_permission))
        val call = (if (command.redial) calls.lastOutgoing() else calls.toCallBack())
            ?: return Step.Failed(s(if (command.redial) R.string.error_no_outgoing else R.string.error_no_calls))
        return Step.Launch(
            listOf(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", call.number, null))),
            spoken = s(if (command.redial) R.string.say_redial else R.string.say_call_back, call.who),
        )
    }

    // endregion

    /** YouTube's own search, or its results page (which the app opens too). */
    private fun youTubeSearch(query: String) = listOf(
        Intent(Intent.ACTION_SEARCH).setPackage(MusicApp.YOUTUBE.packageName).putExtra(SearchManager.QUERY, query),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))),
    )

    // region Reminders

    /**
     * Sets the reminder, or asks what's missing: "When should I remind you?" (and, for a bare
     * "remind me", what about first). The answer is read the way the whole request would be.
     */
    private fun remind(command: Command.Remind): Step {
        if (!reminders.canNotify()) return Step.Failed(s(R.string.error_reminder_notifications))
        val what = command.what
        val time = command.time ?: return if (what == null) {
            Step.Ask(s(R.string.ask_reminder_what)) { answer ->
                if (isCancel(answer)) cancelled() else remind(CommandParser.reminderAbout(answer))
            }
        } else {
            Step.Ask(s(R.string.ask_reminder_when)) { answer ->
                val at = CommandParser.reminderTime(answer)
                when {
                    at != null -> remind(Command.Remind(what, at))
                    isCancel(answer) -> cancelled()
                    // A new request instead of an answer.
                    CommandParser.parse(answer) != null -> null
                    else -> Step.Failed(s(R.string.error_reminder_time))
                }
            }
        }
        val now = LocalDateTime.now()
        val at = time.resolve(now)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val shown = what?.replaceFirstChar { it.titlecase(locale()) }
        reminders.add(millis, shown)
        val whenText = reminderWhen(time, at, now)
        val said = when {
            what == null -> s(R.string.say_reminder_plain, whenText)
            else -> s(R.string.say_reminder, whenText, Person.second(what))
        }
        val confirmation = s(R.string.done_reminder, TimeText.clock(context, at.hour, at.minute))
        return Step.Done(confirmation, spoken = said)
    }

    private fun showReminders(): Step {
        val upcoming = reminders.upcoming()
        if (upcoming.isEmpty()) return s(R.string.say_no_reminders).let { Step.Done(it, spoken = it) }
        val now = LocalDateTime.now()
        val items = upcoming.take(MAX_LISTED_REMINDERS).map { reminder ->
            val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(reminder.at), ZoneId.systemDefault())
            val whenText = reminderWhen(null, at, now)
            reminder.text?.let { s(R.string.say_reminder_item, whenText, Person.second(it)) } ?: whenText
        }
        val count = strings().resources.getQuantityString(R.plurals.say_reminders_count, upcoming.size, upcoming.size)
        val said = "$count ${items.joinToString("; ")}."
        return Step.Done(count.trimEnd(':'), spoken = said)
    }

    /** "in 20 minutes", "today at 17:00", "tomorrow at 9:00", "on Monday at 9:00", "on 21 May at 9:00". */
    private fun reminderWhen(time: ReminderTime?, at: LocalDateTime, now: LocalDateTime): String {
        if (time is ReminderTime.After && time.seconds < SECONDS_PER_DAY) {
            return s(R.string.reminder_when_in, TimeText.spokenDuration(strings(), time.seconds))
        }
        val clock = TimeText.clock(context, at.hour, at.minute)
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        return when {
            days == 0L -> s(R.string.reminder_when_today, clock)
            days == 1L -> s(R.string.reminder_when_tomorrow, clock)
            days in 2..6 -> s(R.string.reminder_when_day, strings().resources.getStringArray(R.array.reminder_weekdays)[at.dayOfWeek.value - 1], clock)
            else -> s(R.string.reminder_when_date, at.format(DateTimeFormatter.ofPattern("d MMMM", locale())), clock)
        }
    }

    private fun isCancel(answer: String) = answer.trim().lowercase(locale()).trimEnd('.', '!') in CANCEL_WORDS

    private fun cancelled(): Step = s(R.string.say_reminder_cancelled).let { Step.Done(it, spoken = it) }

    private fun locale() = strings().resources.configuration.locales[0]

    // endregion

    // region Parking and location

    private suspend fun saveParking(): Step {
        val here = location.precise() ?: return Step.Failed(s(R.string.error_no_fix))
        parking.save(here)
        val said = if (here.hasAccuracy() && here.accuracy > ROUGH_METERS) s(R.string.say_parking_rough, here.accuracy.roundToInt()) else s(R.string.say_parking)
        return Step.Done(s(R.string.done_parking), spoken = said)
    }

    /** Walking directions back to the car in Google Maps, or the spot on a map. */
    private fun findCar(command: Command.FindCar): Step {
        val spot = parking.spot() ?: return Step.Failed(s(R.string.error_no_parking))
        val at = String.format(Locale.ROOT, "%.6f,%.6f", spot.latitude, spot.longitude)
        val map = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at(" + Uri.encode(s(R.string.parking_label)) + ")"))
        val minutes = ((System.currentTimeMillis() - spot.time) / 60_000L).toInt()
        val ago = when {
            minutes < 1 -> s(R.string.say_parked_just_now)
            minutes < 120 -> s(R.string.say_parked_ago, TimeText.spokenDuration(strings(), minutes * 60))
            // Hours only, after the first two.
            minutes < 24 * 60 -> s(R.string.say_parked_ago, TimeText.spokenDuration(strings(), minutes / 60 * 3600))
            else -> s(R.string.say_parked_on, Instant.ofEpochMilli(spot.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM", locale())))
        }
        if (!command.directions) return Step.Launch(listOf(map), spoken = s(R.string.say_car_here, ago))
        return Step.Launch(
            listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$at&mode=w")).setPackage(NavigationApp.GOOGLE_MAPS.packageName),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$at&travelmode=walking")),
                map,
            ),
            spoken = s(R.string.say_find_car, ago),
        )
    }

    /** A text message to [number] with a map link to where the phone is; the user sends it. */
    private suspend fun shareLocation(name: String, number: String): Step {
        val here = location.precise() ?: location.current() ?: return Step.Failed(s(R.string.error_no_fix))
        val link = String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", here.latitude, here.longitude)
        val body = s(R.string.share_location_body, link)
        return Step.Launch(
            listOf(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", body)),
            spoken = s(R.string.say_share_location, name),
        )
    }

    // endregion

    // region Directions

    /**
     * Turn-by-turn directions in the navigation app the user named or picked in settings (Google
     * Maps' "google.navigation:" link, Waze's deep link), or a plain map for "show ... on the map".
     * Home and work are the addresses saved in settings; without one, Waze's own saved Home or Work.
     */
    private fun navigate(command: Command.Navigate): Step {
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(command.destination)))
        if (command.map) return Step.Launch(listOf(geo))
        val app = navigationApp(command.app)
        val place = command.place
        val address = place?.let(::savedAddress)
        if (place != null && address == null) {
            val waze = app == NavigationApp.WAZE || isInstalled(NavigationApp.WAZE.packageName)
            if (!waze) return Step.Failed(s(if (place == SavedPlace.HOME) R.string.error_no_home else R.string.error_no_work))
            val favorite = if (place == SavedPlace.HOME) "home" else "work"
            return Step.Launch(wazeIntents("favorite=$favorite&navigate=yes"))
        }
        val destination = Uri.encode(address ?: command.destination)
        val intents = when (app) {
            NavigationApp.WAZE -> wazeIntents("q=$destination&navigate=yes")
            NavigationApp.GOOGLE_MAPS -> listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$destination")).setPackage(app.packageName),
            )
            null -> emptyList()
        }
        return Step.Launch(intents + Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$destination")) + geo)
    }

    /** Waze's own link first, then its web link (which Waze also opens). */
    private fun wazeIntents(query: String) = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("waze://?$query")).setPackage(NavigationApp.WAZE.packageName),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?$query")).setPackage(NavigationApp.WAZE.packageName),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?$query")),
    )

    /** The app named in the request, else the one picked in settings, else the first installed. */
    private fun navigationApp(requested: NavigationApp?): NavigationApp? {
        val chosen = requested ?: when (settings().navigationApp) {
            NavigationChoice.GOOGLE_MAPS -> NavigationApp.GOOGLE_MAPS
            NavigationChoice.WAZE -> NavigationApp.WAZE
            NavigationChoice.AUTO -> null
        }
        if (chosen != null && isInstalled(chosen.packageName)) return chosen
        return listOf(NavigationApp.GOOGLE_MAPS, NavigationApp.WAZE).firstOrNull { isInstalled(it.packageName) }
    }

    private fun savedAddress(place: SavedPlace): String? = when (place) {
        SavedPlace.HOME -> settings().homeAddress
        SavedPlace.WORK -> settings().workAddress
    }.trim().takeIf { it.isNotEmpty() }

    // endregion

    // region Integrations

    /** Whether a spoken request nothing else understood may be offered to an integration ([tryIntegrations]). */
    val takesUnknown: Boolean get() = integrations.takesUnknown

    /**
     * A spoken request nothing else understood, offered to the installed integrations ("close the
     * living room blinds" for Home Assistant). Null when none understands it either.
     */
    suspend fun tryIntegrations(said: String): Step? = integrations.fallback(said)

    // endregion

    private fun isInstalled(packageName: String) =
        runCatching { context.packageManager.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false)

    private companion object {
        const val MAX_LISTED_REMINDERS = 5
        const val SECONDS_PER_DAY = 24 * 3600

        /** A fix less exact than this is mentioned when saving where the car is. */
        const val ROUGH_METERS = 100f

        /** "Never mind" in answer to "When should I remind you?". */
        val CANCEL_WORDS = setOf("cancel", "never mind", "nevermind", "forget it", "no", "nothing", "stop")

        /** How long an event lasts when the user didn't say. */
        const val DEFAULT_EVENT_MINUTES = 60
    }
}
