package com.bestassistant.skills.places

import com.bestassistant.commands.Command
import com.bestassistant.commands.SavedPlace
import com.bestassistant.skills.Texts
import com.bestassistant.skills.spokenDuration
import com.fastsearch.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** What directions and the parked car say. */
class PlaceWords(private val texts: Texts) {

    private fun s(id: Int, vararg args: Any): String = texts.get(id, *args)

    fun navigateReply(c: Command.Navigate): String = when {
        c.map -> s(R.string.say_map, c.destination)
        c.place == SavedPlace.HOME -> s(R.string.say_navigate_home)
        c.place == SavedPlace.WORK -> s(R.string.say_navigate_work)
        else -> s(R.string.say_navigate, c.destination)
    }

    /** No address saved for [place], and no Waze to fall back on. */
    fun noAddress(place: SavedPlace): String = s(if (place == SavedPlace.HOME) R.string.error_no_home else R.string.error_no_work)

    fun noLocationAccess(): String = s(R.string.error_location_permission)

    fun noFix(): String = s(R.string.error_no_fix)

    fun parked(): String = s(R.string.done_parking)

    /** Said once the spot is saved; [roughMeters] when the fix was too rough to rely on. */
    fun parkedReply(roughMeters: Int?): String = if (roughMeters != null) s(R.string.say_parking_rough, roughMeters) else s(R.string.say_parking)

    fun noParking(): String = s(R.string.error_no_parking)

    /** The name of the pin on the map. */
    fun carLabel(): String = s(R.string.parking_label)

    /** When the car was parked, [minutes] ago, on [day]: "You parked 2 hours ago." */
    fun parkedAgo(minutes: Int, day: LocalDate): String = when {
        minutes < 1 -> s(R.string.say_parked_just_now)
        minutes < 120 -> s(R.string.say_parked_ago, texts.spokenDuration(minutes * 60))
        // Hours only, after the first two.
        minutes < 24 * 60 -> s(R.string.say_parked_ago, texts.spokenDuration(minutes / 60 * 3600))
        else -> s(R.string.say_parked_on, day.format(DateTimeFormatter.ofPattern("d MMMM", texts.locale)))
    }

    /** The car on a map, or walking directions to it ([directions]), with when it was parked ([ago]). */
    fun findCar(directions: Boolean, ago: String): String = s(if (directions) R.string.say_find_car else R.string.say_car_here, ago)

    /** Said for "take me to my car" when its step says nothing itself. */
    fun findCarReply(): String = s(R.string.say_find_car, "")
}
