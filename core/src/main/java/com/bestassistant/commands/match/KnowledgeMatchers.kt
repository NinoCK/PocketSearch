package com.bestassistant.commands.match

import com.bestassistant.commands.ChanceKind
import com.bestassistant.commands.Command
import com.bestassistant.commands.Currencies
import com.bestassistant.commands.Dates
import com.bestassistant.commands.Spoken
import com.bestassistant.commands.UnitConverter
import com.bestassistant.commands.WeatherDay
import com.bestassistant.commands.WorldClock
import com.bestassistant.commands.match.Words.words
import com.bestassistant.commands.route.Matcher
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** Questions answered on the spot: the weather, the time, dates, name days, words, topics, money, units and chance. */
object KnowledgeMatchers {

    val weather: Matcher = Matcher("weather") { weather(it.text) }
    val sun: Matcher = Matcher("sun") { sun(it.text) }
    val sayAgain: Matcher = Matcher("sayAgain") { if (again.matches(it.text)) Command.SayAgain else null }
    val clock: Matcher = Matcher("clock") { clock(it.text) }
    val dates: Matcher = Matcher("dates") { dates(it.text, it.now) }
    val nameDays: Matcher = Matcher("nameDays") { nameDays(it.text, it.now) }
    val dictionary: Matcher = Matcher("dictionary") { dictionary(it.text) }
    val lookup: Matcher = Matcher("lookup") { lookup(it.text) }
    val currency: Matcher = Matcher("currency") { currency(it.text) }
    val conversion: Matcher = Matcher("conversion") { conversion(it.text) }
    val chance: Matcher = Matcher("chance") { chance(it.text) }

    private val nameDaysLead = Regex(
        "^(?:who|who's|who is|whose|who all) (?:is )?(?:celebrating|celebrates|celebrate|has (?:a |their )?name ?day|" +
            "have (?:a |their )?name ?days?|name ?days? (?:is|are) it|name ?day is it)(?: (today|tomorrow|yesterday))?$",
    )
    private val nameDaysList = Regex(
        "^(?:what are |what's |what is |show me |tell me |list |read )?(?:the )?(?:(today|tomorrow|yesterday)'s )?(?:greek )?" +
            "name ?days?(?: (?:for |of )?(today|tomorrow|yesterday))?$",
    )
    private val whoseNameDay = Regex("^whose name ?day is (?:it )?(today|tomorrow|yesterday)$")
    private val nameDayOf = listOf(
        Regex("^when(?: is|'s) (?:the )?name ?day (?:of|for) (.+)$"),
        Regex("^when(?: is|'s) (.+?)(?:'s|s'|') name ?day$"),
        Regex("^when(?: is|'s) (.+?) name ?day$"),
        Regex("^when does (.+?) (?:celebrate|have (?:a |their |his |her )?name ?day)(?: (?:their|his|her) name ?day)?$"),
        Regex("^(?:the )?name ?day (?:of|for) (.+)$"),
        Regex("^(.+?)(?:'s)? name ?day$"),
    )
    private val notNames = setOf(
        "my", "your", "his", "her", "their", "the", "today", "tomorrow", "yesterday", "greek", "a", "today's", "tomorrow's", "happy",
    )

    private fun nameDays(text: String, now: LocalDateTime): Command? {
        val day = (nameDaysLead.matchEntire(text) ?: whoseNameDay.matchEntire(text))?.groupValues?.get(1)
            ?: nameDaysList.matchEntire(text)?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
        if (day != null) {
            val offset = when (day) {
                "tomorrow" -> 1L
                "yesterday" -> -1L
                else -> 0L
            }
            return Command.NameDays(now.toLocalDate().plusDays(offset))
        }
        val name = nameDayOf.firstNotNullOfOrNull { it.matchEntire(text)?.groupValues?.get(1) }?.trim() ?: return null
        if (name.isEmpty() || name in notNames || words(name).size > 3) return null
        return Command.NameDay(name.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } })
    }

    private val coin = Regex("^(?:(?:flip|toss|throw|spin)(?: me)? (?:a |the |one |an )?coin|coin (?:flip|toss)|heads or tails|flip a coin heads or tails)$")
    private val dice = Regex(
        "^(?:roll|throw|toss|cast)(?: me)?(?: (?:a|an|the|one|some|(\\d+)))?(?: (\\d+)[ -]?sided)? (?:dice|die|d(\\d+))$|^(?:dice|die) roll$|" +
            "^roll (\\d+)?d(\\d+)$",
    )
    private val pickNumber = Regex(
        "^(?:pick|choose|give me|generate|select|tell me|get|think of|say)(?: me)?(?: a| an| one)?(?: random)? number" +
            "(?: (?:between|from) (-?\\d+) (?:and|to|-) (-?\\d+))?$",
    )
    private val aHundred = Regex("(?:^| )(?:a|1) hundred(?= |$)")
    private val aThousand = Regex("(?:^| )(?:a|1) thousand(?= |$)")
    private val randomNumber = Regex("^(?:a )?random number(?: (?:between|from) (-?\\d+) (?:and|to|-) (-?\\d+))?$")

    /** "flip a coin", "roll two dice", "roll a d20", "pick a number from 1 to 10". */
    private fun chance(raw: String): Command? {
        val text = Spoken.digitize(raw).replace(aHundred, " 100").replace(aThousand, " 1000")
            .replace(Words.spaces, " ").trim()
        if (coin.matches(text)) return Command.Chance(ChanceKind.Coin)
        dice.matchEntire(text)?.let { m ->
            val count = (m.groupValues[1].ifEmpty { m.groupValues[4] }).toIntOrNull() ?: 1
            val sides = (m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[5] }).toIntOrNull() ?: 6
            if (count !in 1..MAX_DICE || sides !in 2..MAX_SIDES) return null
            return Command.Chance(ChanceKind.Dice(count, sides))
        }
        val (m, default) = pickNumber.matchEntire(text)?.let { it to 10 } ?: randomNumber.matchEntire(text)?.let { it to 100 } ?: return null
        val low = m.groupValues[1].toIntOrNull() ?: 1
        val high = m.groupValues[2].toIntOrNull() ?: default
        return Command.Chance(ChanceKind.Number(minOf(low, high), maxOf(low, high)))
    }

    private val weatherLead = Regex(
        "^(?:what(?:'s| is| will be| will)(?: the)? |what the |how(?:'s| is| will be)(?: the)? |show(?: me)?(?: the)? |check(?: the)? |" +
            "get(?: the)? |tell me the |current )?(?:weather|forecast|temperature)(?: forecast| like| outside)*(.*)$",
    )
    private val weatherQuestion = Regex(
        "^(?:will it|is it going to|is it gonna|is it|does it look like it(?:'s| is) going to|should i expect)(?: be)? " +
            "(?:raining|rainy|rain|snowing|snowy|snow|sunny|cold|hot|warm|windy|cloudy|chilly|freezing|humid|stormy|storm)((?: .*)?)$",
    )
    private val howHot = Regex("^how (?:hot|cold|warm|windy|humid|chilly|many degrees) (?:is it going to be|is it|will it be)(.*)$")
    private val umbrella = Regex(
        "^(?:(?:do|will) i need(?: to (?:take|bring|wear|carry))?|should i (?:take|bring|wear|carry|pack)) " +
            "(?:(?:an|my) umbrella|(?:a|my) (?:jacket|coat|sweater|raincoat)|sunscreen)(.*)$|^what should i wear((?: today| tomorrow| outside| tonight)?)$",
    )

    /** "any rain today", "chance of rain tomorrow", "what's it like outside". */
    private val rainOrOutside = Regex(
        "^(?:what(?:'s| is| are) the |is there (?:any |an? )?)?(?:(?:chances?|probability) of|any) (?:rain|snow)" +
            "((?: (?:today|tonight|tomorrow|this week|this weekend|expected|in .+))?)$|^(?:what(?:'s| is)|how(?:'s| is)) it (?:like )?outside$",
    )
    private val placeWeather = Regex("^(.+?)(?:'s)? (?:weather|forecast)(?: (?:today|tomorrow|this week|now))?$")
    private val dayWords = mapOf(
        "today" to WeatherDay.TODAY, "tonight" to WeatherDay.TODAY, "now" to WeatherDay.NOW,
        "tomorrow" to WeatherDay.TOMORROW, "this week" to WeatherDay.WEEK, "week" to WeatherDay.WEEK,
        "this weekend" to WeatherDay.WEEK, "weekend" to WeatherDay.WEEK, "next few days" to WeatherDay.WEEK,
        "next week" to WeatherDay.WEEK, "this morning" to WeatherDay.TODAY, "this afternoon" to WeatherDay.TODAY,
        "this evening" to WeatherDay.TODAY, "tomorrow morning" to WeatherDay.TOMORROW, "tomorrow afternoon" to WeatherDay.TOMORROW,
        "tomorrow evening" to WeatherDay.TOMORROW, "tomorrow night" to WeatherDay.TOMORROW,
        // A day of the week is in the week's forecast.
    ) + listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday").associateWith { WeatherDay.WEEK }

    /** [dayWords] as [weatherTail] looks for them, longest first so "this weekend" isn't read as "weekend". */
    private val dayPatterns = dayWords.entries.sortedByDescending { it.key.length }
        .map { (phrase, value) -> Regex(" (?:for |on |over )?(?:the |this |next )?$phrase(?:'s)? ") to value }
    private val weatherFiller = Regex(" (?:(?:is )?(?:(?:going to|gonna) )?be(?: like)?|is like|is|like|outside|expected|today's)(?= )")
    private val weatherPlace = Regex("^(?:in|for|at|near|around|of) (.+)$")
    private val herePlaces = setOf("here", "my area", "my location", "outside", "current location", "near me", "around me", "me", "my city")

    private fun weather(text: String): Command? {
        val tail = weatherLead.matchEntire(text)?.groupValues?.get(1)?.takeIf { it.isEmpty() || it.startsWith(" ") }
            ?: weatherQuestion.matchEntire(text)?.groupValues?.get(1)
            ?: howHot.matchEntire(text)?.groupValues?.get(1)
            ?: umbrella.matchEntire(text)?.let { it.groupValues[1] + it.groupValues[2] }
            ?: rainOrOutside.matchEntire(text)?.groupValues?.get(1)
        if (tail != null) return weatherTail(tail)

        placeWeather.matchEntire(text)?.let { m ->
            val subject = m.groupValues[1].removePrefix("the ").trim()
            val day = when {
                text.endsWith("tomorrow") || subject == "tomorrow" -> WeatherDay.TOMORROW
                text.endsWith("this week") -> WeatherDay.WEEK
                else -> WeatherDay.NOW
            }
            if (subject in dayWords) return Command.Weather(null, dayWords.getValue(subject))
            if (subject in herePlaces || subject == "local") return Command.Weather(null, day)
            // "london weather" yes; "weather channel app" isn't matched here, "bad weather" would be a search.
            if (words(subject).size > 3 || subject in setOf("bad", "good", "nice", "the", "app", "my")) return null
            return Command.Weather(placeName(subject), day)
        }
        return null
    }

    /** What follows "weather": optional day words and an optional "in <place>". */
    private fun weatherTail(rawTail: String): Command.Weather? {
        var tail = " ${rawTail.trim()} "
        var day = WeatherDay.NOW
        for ((pattern, value) in dayPatterns) {
            if (pattern.containsMatchIn(tail)) {
                day = value
                tail = tail.replace(pattern, " ")
            }
        }
        tail = tail.replace(weatherFiller, " ").trim()
        if (tail.isEmpty()) return Command.Weather(null, day)
        val place = weatherPlace.matchEntire(tail)?.groupValues?.get(1)?.trim()
            // "weather london": a short bare tail is a place, unless it names something else.
            ?: tail.takeIf { words(it).size <= 3 && words(it).none { word -> word in notPlaces } }
            ?: return null
        if (place in herePlaces) return Command.Weather(null, day)
        return Command.Weather(placeName(place), day)
    }

    private val again = Regex(
        "^(?:say|read|repeat) (?:that|it|this)(?: to me)?(?: again| once more| one more time)$|^(?:say again|come again|pardon|pardon me)$|" +
            "^repeat (?:that|yourself|the answer|your answer|the last answer|what you (?:just )?said)(?: to me)?$|" +
            "^what (?:did you (?:just )?say|was that|you (?:just )?said)$|^i (?:didn't|did not) (?:hear|catch|get|understand) (?:that|you|it)$",
    )

    private const val SUN_EVENT = "(sunset|sun set|sundown|sunrise|sun rise|sunup)"
    private val sunQuestion = listOf(
        // "sunset" alone may be a film, a song or an app: a time, a day or a place makes it a question.
        Regex("^(?:(?:what time|when)(?:'s| is| will be| will)?|how long (?:until|till|to|before)|what(?:'s| is)) (?:the )?(?:next )?$SUN_EVENT(?: time)?(?: be| is)?( .+)?$"),
        Regex("^(?:the )?$SUN_EVENT times?( .+)?$"),
        Regex("^$SUN_EVENT( (?:today|tonight|tomorrow)(?: in .+)?| in .+)$"),
        Regex("^(?:what time|when) (?:does |will |is )?the sun (sets?|go(?:es)? down|going down|setting|rises?|comes? up|coming up|rising)( .+)?$"),
        Regex("^(?:what time|when) (?:does|will|is) it (?:get|be|getting|start getting) (dark|light)( .+)?$"),
    )
    private val sunDays = mapOf(
        "today" to WeatherDay.TODAY, "tonight" to WeatherDay.TODAY, "this evening" to WeatherDay.TODAY, "this morning" to WeatherDay.TODAY,
        "tomorrow" to WeatherDay.TOMORROW, "tomorrow morning" to WeatherDay.TOMORROW, "tomorrow evening" to WeatherDay.TOMORROW,
    ).entries.sortedByDescending { it.key.length }.map { (phrase, day) -> Regex(" $phrase(?= |$)") to day }
    private val sunPlace = Regex("^(?:in|at|for) (?:the )?(.+)$")
    private val rising = Regex("^(?:sun ?rise|sunup|ris|com|light).*")

    /** "what time is sunset", "when does the sun rise tomorrow", "sunset in athens". */
    private fun sun(text: String): Command? {
        val m = sunQuestion.firstNotNullOfOrNull { it.matchEntire(text) } ?: return null
        var tail = m.groupValues[2]
        var day: WeatherDay? = null
        for ((pattern, value) in sunDays) {
            if (!pattern.containsMatchIn(tail)) continue
            day = value
            tail = tail.replace(pattern, "")
            break
        }
        tail = tail.trim()
        val place = if (tail.isEmpty() || tail in herePlaces) null else sunPlace.matchEntire(tail)?.groupValues?.get(1) ?: return null
        return Command.Sun(rising.matches(m.groupValues[1]), place?.takeIf { it !in herePlaces }, day)
    }

    private val notPlaces = setOf(
        "app", "apps", "channel", "widget", "radar", "map", "maps", "station", "underground", "network",
        "settings", "alert", "alerts", "news", "report", "converter", "conversion", "sensor", "api", "data",
    )

    private fun placeName(raw: String) = raw.trim().removePrefix("the ")

    private val localTime = setOf(
        "time", "the time", "current time", "what time is it", "what's the time", "what is the time", "whats the time",
        "tell me the time", "time now", "date", "the date", "today's date", "todays date", "what's the date",
        "what is the date", "what's today's date", "what is today's date", "what's the date today", "what day is it",
        "what day is it today", "what's today", "what's the day", "date today",
        "what time it is", "what the time is", "do you have the time", "have you got the time", "do you know the time",
        "what date is it", "what is today", "what day of the week is it", "what day of the week is it today", "what month is it",
        "what's the current time", "what's the current date", "current date", "what day it is", "what the date is", "what is the day today",
    )
    private val timeIn = Regex("^(?:what(?:'s| is) the |the |current )?(?:local )?time (?:in|at) (.+)$")
    private val whatTimeIn = Regex("^what time is it (?:in|at) (.+)$")
    private val placeTime = Regex("^(.+?) (?:local )?time$")

    private fun clock(text: String): Command? {
        if (text in localTime) return Command.Clock(null, null)
        val place = timeIn.matchEntire(text)?.groupValues?.get(1)
            ?: whatTimeIn.matchEntire(text)?.groupValues?.get(1)
            ?: placeTime.matchEntire(text)?.groupValues?.get(1)
            ?: return null
        val found = WorldClock.lookup(place) ?: return null
        return Command.Clock(found.zone, found.name)
    }

    private val untilLead = Regex(
        "^(?:how many (?:more )?(days|weeks|sleeps)|how long|how much (?:longer|time)|countdown|count down|days|weeks)" +
            "(?: (?:is it|are there|are left|left|is left|do i have|do we have|remain|remaining|to go|have i got))?" +
            " (?:until|till|til|to|before) (.+?)(?: is| comes| starts)?$",
    )
    private val sinceLead = Regex(
        "^(?:how many (days|weeks)|how long|days|weeks)(?: (?:has it been|have passed|have gone by|is it|ago was it|was it|are there))? since (.+)$",
    )
    private val agoLead = Regex("^how (?:many (days|weeks)|long) ago (?:was|did|is) (.+?)(?: happen)?$")
    private val whenIs = Regex("^when(?: is|'s| will be| does| do| is it) (.+?)(?: this year| next year)?(?: fall| come| be| happen| start)?$")
    private val whatDay = Regex(
        "^(?:what|which) (?:day|weekday)(?: of the week)? (?:is|was|will be|does|did|will|falls|fall)(?: it)?(?: on)? (.+?)" +
            "(?: fall on| falls on| fall| be| land on| on)?(?: this year| next year)?$",
    )
    private val whatDate = Regex("^(?:what(?:'s| is) the date|what date is it|what date will it be|what will the date be|what date is|what date) (.+)$")

    /** "how many days until Christmas", "how long since new year", "what day is March 3rd", "when is Easter". */
    private fun dates(text: String, now: LocalDateTime): Command? {
        val today = now.toLocalDate()
        untilLead.matchEntire(text)?.let { m -> return daysBetween(m.groupValues[2], today, since = false, weeks = m.groupValues[1] == "weeks") }
        (sinceLead.matchEntire(text) ?: agoLead.matchEntire(text))?.let { m ->
            return daysBetween(m.groupValues[2], today, since = true, weeks = m.groupValues[1] == "weeks")
        }
        whenIs.matchEntire(text)?.let { m ->
            val named = Dates.named(m.groupValues[1], today) ?: return null
            // "When is Eleni's name day" is the name days' own question.
            if (!named.isOccasion || named.isNameDay || named.name == null) return null
            val date = named.resolve(today) ?: return null
            return Command.DaysUntil(date, named.name)
        }
        val asked = (whatDay.matchEntire(text) ?: whatDate.matchEntire(text))?.groupValues?.get(1) ?: return null
        val named = Dates.named(asked.removePrefix("it ").removePrefix("going to be "), today) ?: return null
        val date = named.resolve(today) ?: return null
        return Command.WhatDay(date, named.name)
    }

    private fun daysBetween(spec: String, today: LocalDate, since: Boolean, weeks: Boolean): Command? {
        val named = Dates.named(spec, today) ?: return null
        val date = named.resolve(today, past = since) ?: return null
        return Command.DaysUntil(date, named.name, since, weeks)
    }

    private val defineLead = Regex(
        "^(?:define|definition of|definition for|the definition of|the meaning of|meaning of|dictionary|look up the word|" +
            "look up the definition of|look up the meaning of|what(?:'s| is) the (?:definition|meaning|dictionary definition) of|" +
            "give me the definition of|tell me the meaning of|tell me the definition of)(?: the word| the term)? (.+)$",
    )
    private val wordMeaning = Regex("^(?:what does|what do)(?: the word| the term| an?| the)? (.+) mean$|^(.+?) (?:definition|meaning|dictionary definition)$")
    private val spellLead = Regex(
        "^(?:how (?:do you|do i|to|does one|would you|should i|can i|do we) spell|spell(?: out)?|spelling of|the spelling of|" +
            "what(?:'s| is) the spelling of|how is the word)(?: the word| the name)? (.+?)(?: spelled| spelt)?$",
    )
    private val spelled = Regex("^how (?:is|are|do you write|'s)(?: the word)? (.+?) (?:spelled|spelt|written)$")
    private val notWords = setOf("check", "checker", "checking", "check app", "book", "this", "that", "it", "me")

    /** "define serendipity", "what does ubiquitous mean", "how do you spell necessary": words, not topics. */
    private fun dictionary(text: String): Command? {
        (spellLead.matchEntire(text) ?: spelled.matchEntire(text))?.let { m ->
            val word = word(m.groupValues[1]) ?: return null
            return Command.Spell(word)
        }
        val asked = defineLead.matchEntire(text)?.groupValues?.get(1)
            ?: wordMeaning.matchEntire(text)?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
            ?: return null
        // Longer phrases are topics for Wikipedia.
        return word(asked)?.let(Command::Define)
    }

    private fun word(raw: String): String? {
        val word = raw.trim().trim('"', '“', '”', '\'').removePrefix("the word ").trim()
        if (word.isEmpty() || word in notWords || words(word).size > MAX_WORD_PARTS) return null
        return word
    }

    private val whatIs = Regex("^(?:what|who) (?:is|are|was|were)(?: an?| the)? (.+)$")
    private val whatsShort = Regex("^(?:what's|whats|who's|whos)(?: an?| the)? (.+)$")
    private val tellMe = Regex(
        "^(?:tell me about|tell me something about|tell me more about|what do you know about|what can you tell me about|know (?:more )?about|" +
            "(?:give me |find )?(?:some )?(?:info|information) (?:about|on)|explain|define|definition of|meaning of|look up|lookup|" +
            "search wikipedia for|wikipedia|wiki)(?: an?| the)? (.+)$",
    )
    private val whatDoesMean = Regex("^what does(?: an?| the)? (.+) mean$")
    private val onWikipedia = Regex("^(.+?) (?:on |in )?wikipedia$")

    /** Questions that aren't about a topic, or that other parts of the assistant answer. */
    private val notTopics = setOf(
        "up", "new", "going on", "happening", "this", "that", "it", "there", "you", "your name", "my name",
        "the matter", "wrong", "next", "on", "playing", "this song", "calling",
    )

    private fun lookup(text: String): Command? {
        val topic = whatDoesMean.matchEntire(text)?.groupValues?.get(1)
            ?: whatIs.matchEntire(text)?.groupValues?.get(1)
            ?: whatsShort.matchEntire(text)?.groupValues?.get(1)
            ?: tellMe.matchEntire(text)?.groupValues?.get(1)
            ?: onWikipedia.matchEntire(text)?.groupValues?.get(1)
            ?: return null
        val cleaned = topic.trim().removePrefix("the ").trim()
        if (cleaned.isEmpty() || cleaned in notTopics) return null
        // "what is 12*7" is the calculator's.
        if (com.fastsearch.search.Calculator.evaluate(cleaned) != null) return null
        return Command.Lookup(cleaned)
    }

    private fun conversion(text: String): Command? = UnitConverter.parse(text)?.let(Command::Convert)

    private fun currency(text: String): Command? = Currencies.parse(text)

    private const val MAX_DICE = 10
    private const val MAX_SIDES = 1000
    private const val MAX_WORD_PARTS = 3
}
