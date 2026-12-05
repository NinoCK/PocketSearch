package com.bestassistant.commands.route

import com.bestassistant.commands.match.CalendarMatchers
import com.bestassistant.commands.match.ClockMatchers
import com.bestassistant.commands.match.DeviceMatchers
import com.bestassistant.commands.match.IntegrationMatcher
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.match.MediaMatchers
import com.bestassistant.commands.match.PeopleMatchers
import com.bestassistant.commands.match.PlaceMatchers
import com.bestassistant.commands.match.ReminderMatchers
import com.bestassistant.commands.match.RoutineMatcher
import com.bestassistant.commands.match.RoutineTrigger
import com.bestassistant.commands.match.SearchMatchers
import com.bestassistant.integration.RequestParser
import com.bestassistant.integration.Slot

/**
 * The order matchers are asked in, which decides between two that accept the same words. Each
 * matcher says what it has to come before, with a phrase both accept; one that says nothing is asked
 * before no other matcher that accepts a phrase known today, and stays where it always was. `MatcherOverlapTest` holds every
 * phrase two matchers claim today, and fails when a new one appears.
 */
object MatcherOrder {

    /**
     * [builtIn] with each of [parsers] (an integration's id and its parser, in the order they're
     * asked) at both slots, and the user's [routines].
     */
    fun installed(parsers: List<Pair<String, RequestParser>>, routines: List<RoutineTrigger> = emptyList()): List<Matcher> =
        builtIn(
            parsers.map { (id, parser) -> IntegrationMatcher(id, parser, Slot.EARLY) },
            parsers.map { (id, parser) -> IntegrationMatcher(id, parser, Slot.LATE) },
            RoutineMatcher(routines),
        )

    /**
     * PocketSearch's own matchers, the user's [routines] first, and the installed integrations':
     * [integrations] right after the phone's own controls, [lateIntegrations] just before searching.
     */
    fun builtIn(integrations: List<Matcher>, lateIntegrations: List<Matcher>, routines: Matcher): List<Matcher> = buildList {
        // First: a routine can be called anything the user likes ("good morning", "movie night").
        add(routines)
        // Before the web search, Wikipedia and apps: "search youtube for cat videos", "show me funny dogs on youtube".
        add(SearchMatchers.youTube)
        // Before Wikipedia and apps: "what are my reminders", "show me my reminders".
        add(ReminderMatchers.reminder)
        // Before directions: "take me to my car" is the parked car, not a place called "my car".
        add(PlaceMatchers.parking)
        // Before Wikipedia: "what's my location".
        add(PlaceMatchers.whereAmI)
        // Before texting: "text alex my current location" sends where I am, not those words.
        add(PlaceMatchers.shareLocation)
        // Before Wikipedia: "what's the exchange rate from dollars to euros".
        add(KnowledgeMatchers.currency)
        // Before Wikipedia: "what is 5 km in miles".
        add(KnowledgeMatchers.conversion)
        // Before alarms and Home Assistant: "cancel my 7am alarm" would otherwise set a 7am alarm called "cancel".
        add(ClockMatchers.clockControls)
        // Before apps: "start a countdown for 2 hours".
        add(ClockMatchers.timer)
        // Before Home Assistant: "turn off the 7:30 pm alarm" is the phone's (the controls above take it first).
        add(ClockMatchers.alarm)
        // Before Wikipedia and apps: "what's on my calendar", "show me my schedule".
        add(CalendarMatchers.calendar)
        // Before Home Assistant: "turn on the flashlight" is the phone's torch.
        add(DeviceMatchers.flashlight)
        add(DeviceMatchers.volume)
        // Before Home Assistant and calls: "mute my phone" is the ringer, "ring mode" no one called "mode".
        add(DeviceMatchers.phoneSettings)
        // Before quick settings and Wikipedia: "battery" is the level, not the battery saver.
        add(DeviceMatchers.battery)
        // Before music and Home Assistant: "play next song", "shuffle off", "turn on shuffle".
        add(MediaMatchers.media)
        // Before music and the weather: "play inception" is the movie, "what's the temperature in the bedroom" the house.
        addAll(integrations)
        add(KnowledgeMatchers.chance)
        add(MediaMatchers.music)
        // Before Wikipedia: "what's the weather", "what's the temperature".
        add(KnowledgeMatchers.weather)
        // Before dates and Wikipedia: "how long until sunset", "what's the sunset time".
        add(KnowledgeMatchers.sun)
        add(KnowledgeMatchers.sayAgain)
        // Before dates and Wikipedia: "what's the date today" is today's date, said by the clock.
        add(KnowledgeMatchers.clock)
        // Before Wikipedia: "what's the date next friday".
        add(KnowledgeMatchers.dates)
        add(KnowledgeMatchers.nameDays)
        // Before calling: "call the last number again" is a redial, not a contact called "the last number again".
        add(PeopleMatchers.calls)
        // Before apps: "start recording video".
        add(DeviceMatchers.camera)
        // Before apps: "show me berlin on the map", "go to work".
        add(PlaceMatchers.navigate)
        add(PeopleMatchers.call)
        add(PeopleMatchers.message)
        // Before Home Assistant and apps: "turn off wifi", "open wifi settings".
        add(DeviceMatchers.panel)
        // Before Wikipedia: "define serendipity" is the dictionary's word, not an article.
        add(KnowledgeMatchers.dictionary)
        // After everything PocketSearch does itself; before apps: "run task bedtime", "open the blinds".
        addAll(lateIntegrations)
        // Before Wikipedia: "look up train times online".
        add(SearchMatchers.webSearch)
        add(KnowledgeMatchers.lookup)
        // Last: anything after "open" or "show me" could be an app's name.
        add(SearchMatchers.openApp)
    }
}
