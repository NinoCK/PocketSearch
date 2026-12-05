package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.NavigationApp
import com.bestassistant.commands.SavedPlace
import com.bestassistant.commands.route.Matcher
import java.util.Locale

/** Where to go and where things are: directions and maps, the parked car, sending where I am. */
object PlaceMatchers {

    val navigate: Matcher = Matcher("navigate") { navigate(it.text) ?: wantToGo(it.raw) }
    val parking: Matcher = Matcher("parking") { parking(it.text) }
    val whereAmI: Matcher = Matcher("whereAmI") { if (whereAmI(it.text)) Command.WhereAmI else null }
    val shareLocation: Matcher = Matcher("shareLocation") { shareLocation(it.text) }

    private val saveParking = setOf(
        "remember where i parked", "remember where i parked my car", "remember where i parked the car", "remember where i've parked",
        "remember where my car is", "remember my parking spot", "remember my parking space", "remember my parking location",
        "remember this parking spot", "remember where the car is", "save my parking spot", "save my parking space",
        "save my parking location", "save parking spot", "save parking location", "save my parking", "save where i parked",
        "mark my parking spot", "note where i parked", "i parked here", "i've parked here", "i have parked here", "i just parked",
        "i just parked here", "my car is parked here", "remember i parked here", "remember my parking", "remember where i left my car", "remember where i left the car", "i parked my car here", "i parked the car here",
    )
    private val findCarDirections = Regex(
        "^(?:(?:take|bring|walk|lead|guide|navigate|get|direct)(?: me)?(?: back)? to|(?:directions|navigation|route) (?:back )?to|" +
            "how do i get (?:back )?to) (?:my|the) (?:car|parked car|parking spot|parking space)$",
    )
    private val findCarMap = setOf(
        "where did i park", "where did i park my car", "where did i park the car", "where is my car", "where's my car",
        "where is the car", "where's the car", "find my car", "find the car", "where my car is", "where i parked", "where i parked my car", "where did i leave my car", "where did i leave the car",
        "where is my car parked", "show me my car", "show me where i parked", "where am i parked", "where's my parking spot",
        "where is my parking spot", "where did i leave the car parked",
    )

    /** "save my parking location", "save the car's location", "remember this spot". */
    private val saveSpot = Regex(
        "^(?:save|remember|store|mark|note|record|log|pin) (?:(?:my|the|this|current) )*(?:parking|parked|car(?:'s)?|parked car(?:'s)?|parking car) " +
            "(?:location|spot|space|place|position|here)$|^(?:save|remember|mark|pin) (?:my (?:current )?location|this (?:location|spot|place))$|" +
            "^(?:i am|i'm|we|we're|we are|we have|we've) parked here$",
    )

    private fun parking(text: String): Command? = when {
        text in saveParking || saveSpot.matches(text) -> Command.SaveParking
        findCarDirections.matches(text) -> Command.FindCar(directions = true)
        text in findCarMap -> Command.FindCar(directions = false)
        else -> null
    }

    private val here = Regex(
        "^where (?:am i|are we|i am|we are)(?: at)?$|^what(?:'s| is) (?:my|our|the) (?:current |exact )?(?:location|address|position|whereabouts)$|" +
            "^(?:what|which) (?:street|road|city|town|village|area|neighborhood|neighbourhood|place|country) (?:am i|are we)(?: (?:in|on|at))?$|" +
            "^(?:what|which) (?:street|road|city|town|village|area|neighborhood|neighbourhood|place) is this$|^my (?:current )?address$",
    )

    private fun whereAmI(text: String): Boolean = here.matches(text)

    private val myLocation = "(?:my (?:current |exact )?(?:location|position|whereabouts)|where i am|where i'm at|where i'm)"
    private val locationTo = Regex("^(?:send|share|text|message|sms|give)(?: my)? (?:current )?(?:location|position|whereabouts|where i am) (?:to|with) (.+)$")
    private val personLocation = Regex("^(?:send|text|message|sms|tell|show|give) (.+?) $myLocation$")
    private val myLocationTo = Regex("^(?:send|share|text) $myLocation (?:to|with) (.+)$")

    private fun shareLocation(text: String): Command? {
        val who = (locationTo.matchEntire(text) ?: personLocation.matchEntire(text) ?: myLocationTo.matchEntire(text))
            ?.groupValues?.get(1)?.trim() ?: return null
        if (who.isEmpty() || who in setOf("me", "myself", "it", "us")) return null
        return Command.ShareLocation(who.removePrefix("to ").trim())
    }

    private val navigation = Regex(
        "^(?:navigate|navigation|directions|get directions|give me directions|show me directions|route|start navigation|start navigating)" +
            "(?: me)?(?: to| for)? (.+)$",
    )
    // "drive" and "walk" alone are too ambiguous ("drive files"); they need a "to".
    private val travelTo = Regex("^(?:drive|walk|cycle|take me|bring me|how do i get|how to get|how can i get|get me|head|let's go|lets go) (?:me )?to (.+)$")
    private val mapQuery = Regex("^(?:show |find )?(?:me )?(.+?) on (?:the |a )?maps?$")
    private val mapOf = Regex("^(?:show me |open )?(?:a )?map of (.+)$")

    /** "take me home", "drive to work", "go home": a saved place needs no "to" ("drive home"). */
    private val placeTrip = Regex(
        "^(?:navigate|navigation|directions|get directions|give me directions|route|take me|bring me|get me|drive|walk|cycle|" +
            "go|head|let's go|lets go|how do i get|how to get|how can i get|i want to go|start navigation)(?: me)?(?: back)?(?: to| for)? (.+)$",
    )
    private val savedPlaces = mapOf(
        "home" to SavedPlace.HOME, "my home" to SavedPlace.HOME, "my house" to SavedPlace.HOME, "my place" to SavedPlace.HOME,
        "the house" to SavedPlace.HOME,
        "work" to SavedPlace.WORK, "my work" to SavedPlace.WORK, "the office" to SavedPlace.WORK, "my office" to SavedPlace.WORK,
        "office" to SavedPlace.WORK, "my job" to SavedPlace.WORK, "my workplace" to SavedPlace.WORK,
    )

    /** "... with waze", "... on google maps": the navigation app the user asked for. */
    private val withNavigationApp: Regex by lazy {
        Regex("^(.+?) (?:on|in|with|using|via|through) (${NavigationApp.allAliases.joinToString("|") { Regex.escape(it) }})(?: app)?$")
    }

    /** "waze home", "waze to the airport" ("ways to save money" stays a search). */
    private val appFirst = Regex("^waze (?:me )?(?:to )?(.+)$")

    private const val FIND = "(?:where(?:'s| is| are| can i find)|find(?: me)?|show me|locate|look for|is there|are there)"
    private const val NEARBY = "(?:near me|nearby|near here|near by|around here|around me|close to me|close by|in the area)"

    /** Places around here, on the map: "where's the nearest pharmacy", "find a gas station near me". */
    private val nearest = Regex("^$FIND (?:the |an? |my )?(?:nearest|closest) (.+?)(?: to me| to here| $NEARBY)?$")
    private val nearestAlone = Regex("^(?:the )?(?:nearest|closest) (?!neighbou?r)(\\S+(?: \\S+)?)$")
    private val nearby = Regex("^$FIND (?!my )(?:any |an? |the |some )?(.+?) $NEARBY$")

    /** "how long does it take to get home", "how far is the airport from here": the directions say. */
    private val howLong = Regex(
        "^how (?:long|far)(?: (?:does|will|would) it take(?: me)?| is it)? to (?:get|drive|walk|go|travel) (?:to (.+)|(home))$|" +
            "^how far (?:away )?is (?:it to )?(?:(.+?) from here|(home|work|the office|my house))$|^how far is it to (.+)$",
    )

    /** "Go to" alone may be an app; somewhere the user wants to go is a place. */
    private val wantToGo = Regex("\\bi(?: want| need| have| would like|'d like) to go to (?!bed|sleep|the (?:bathroom|toilet))(.+?)(?: please)?[.!]?$")

    private fun wantToGo(raw: String): Command? =
        wantToGo.find(raw.trim().lowercase(Locale.ROOT).replace('’', '\''))?.let { navigate("navigate to ${it.groupValues[1]}") }

    private fun navigate(text: String): Command? {
        howLong.matchEntire(text)?.let { m -> return navigate("navigate to " + m.groupValues.drop(1).first { it.isNotEmpty() }) }
        (nearest.matchEntire(text) ?: nearestAlone.matchEntire(text) ?: nearby.matchEntire(text))?.let { m ->
            return Command.Navigate(m.groupValues[1].trim(), map = true)
        }
        var request = text
        var app: NavigationApp? = null
        withNavigationApp.matchEntire(text)?.let { m ->
            request = m.groupValues[1].trim()
            app = NavigationApp.fromName(m.groupValues[2])
        }
        if (app == null) {
            appFirst.matchEntire(request)?.let { m ->
                app = NavigationApp.WAZE
                request = "navigate to " + m.groupValues[1].trim()
            }
        }
        placeTrip.matchEntire(request)?.let { m ->
            val name = m.groupValues[1].trim()
            savedPlaces[name]?.let { place -> return Command.Navigate(placeName(place), place, app) }
        }
        val map = mapQuery.matchEntire(request) ?: mapOf.matchEntire(request)
        val destination = navigation.matchEntire(request)?.groupValues?.get(1)
            ?: travelTo.matchEntire(request)?.groupValues?.get(1)
            ?: map?.groupValues?.get(1)
            ?: return null
        val cleaned = destination.removePrefix("to ").removePrefix("the ").trim()
        if (cleaned.isEmpty() || cleaned in setOf("my phone", "my car keys")) return null
        savedPlaces[cleaned]?.let { return Command.Navigate(placeName(it), it, app) }
        return Command.Navigate(cleaned, app = app, map = map != null && app == null)
    }

    private fun placeName(place: SavedPlace) = when (place) {
        SavedPlace.HOME -> "home"
        SavedPlace.WORK -> "work"
    }
}
