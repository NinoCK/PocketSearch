package com.bestassistant.skills.places

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.bestassistant.commands.Command
import com.bestassistant.commands.match.PlaceMatchers
import com.bestassistant.commands.NavigationApp
import com.bestassistant.commands.SavedPlace
import com.bestassistant.integration.Step
import com.bestassistant.parking.Parking
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.hasApp
import com.bestassistant.skills.skillOf
import com.bestassistant.weather.DeviceLocation
import com.fastsearch.data.AppSettings
import com.fastsearch.data.NavigationChoice
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Getting somewhere: directions in the navigation app the user named or picked in settings, a
 * place on a map, and where the car was parked.
 */
class PlaceSkills(private val host: SkillHost) {

    val words = PlaceWords(host.texts)

    private val context: Context get() = host.app
    private val settings: AppSettings get() = host.settings
    private val location: DeviceLocation get() = host.location
    private val parking: Parking get() = host.parking

    /** Said by its step, which knows how exact the spot is. */
    val saveParking = skillOf<Command.SaveParking>(
        "save_parking",
        matchers = listOf(PlaceMatchers.parking),
        needs = setOf(Requirement.LOCATION),
    ) { _, _ -> if (location.hasPermission()) Step.Remote { saveParking() } else Step.Failed(words.noLocationAccess()) }

    val findCar = skillOf<Command.FindCar>("find_car", reply = { _, _ -> words.findCarReply() }) { c, _ -> findCar(c) }

    val navigate = skillOf<Command.Navigate>(
        "navigate",
        matchers = listOf(PlaceMatchers.navigate),
        reply = { c, _ -> words.navigateReply(c) },
    ) { c, _ -> navigate(c) }

    /** In the order their matchers are asked: the car before other trips ("take me to my car"). */
    val all: List<Skill<*>> = listOf(saveParking, findCar, navigate)

    private suspend fun saveParking(): Step {
        val here = location.precise() ?: return Step.Failed(words.noFix())
        parking.save(here)
        val rough = if (here.hasAccuracy() && here.accuracy > ROUGH_METERS) here.accuracy.roundToInt() else null
        return Step.Done(words.parked(), spoken = words.parkedReply(rough))
    }

    /** Walking directions back to the car in Google Maps, or the spot on a map. */
    private fun findCar(command: Command.FindCar): Step {
        val spot = parking.spot() ?: return Step.Failed(words.noParking())
        val at = String.format(Locale.ROOT, "%.6f,%.6f", spot.latitude, spot.longitude)
        val map = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at(" + Uri.encode(words.carLabel()) + ")"))
        val minutes = ((System.currentTimeMillis() - spot.time) / 60_000L).toInt()
        val ago = words.parkedAgo(minutes, Instant.ofEpochMilli(spot.time).atZone(ZoneId.systemDefault()).toLocalDate())
        if (!command.directions) return Step.Launch(listOf(map), spoken = words.findCar(directions = false, ago))
        return Step.Launch(
            listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$at&mode=w")).setPackage(NavigationApp.GOOGLE_MAPS.packageName),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$at&travelmode=walking")),
                map,
            ),
            spoken = words.findCar(directions = true, ago),
        )
    }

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
            val waze = app == NavigationApp.WAZE || context.hasApp(NavigationApp.WAZE.packageName)
            if (!waze) return Step.Failed(words.noAddress(place))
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
        val chosen = requested ?: when (settings.navigationApp) {
            NavigationChoice.GOOGLE_MAPS -> NavigationApp.GOOGLE_MAPS
            NavigationChoice.WAZE -> NavigationApp.WAZE
            NavigationChoice.AUTO -> null
        }
        if (chosen != null && context.hasApp(chosen.packageName)) return chosen
        return listOf(NavigationApp.GOOGLE_MAPS, NavigationApp.WAZE).firstOrNull { context.hasApp(it.packageName) }
    }

    private fun savedAddress(place: SavedPlace): String? = when (place) {
        SavedPlace.HOME -> settings.homeAddress
        SavedPlace.WORK -> settings.workAddress
    }.trim().takeIf { it.isNotEmpty() }

    private companion object {
        /** A fix less exact than this is mentioned when saving where the car is. */
        const val ROUGH_METERS = 100f
    }
}
