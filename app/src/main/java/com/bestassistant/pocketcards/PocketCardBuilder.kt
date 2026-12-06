package com.bestassistant.pocketcards

import com.bestassistant.parking.Parking
import com.bestassistant.reminders.Reminder
import com.bestassistant.routines.Routine

/**
 * What a tap on a card, a row or a button does, as plain data: [PocketCardsBundles] turns each into
 * the explicit, immutable `PendingIntent` the contract asks for.
 */
sealed interface CardTap {
    /** Opens the assistant with [query] typed in ("show my reminders"), so the answer is one tap away. */
    data class Ask(val query: String) : CardTap

    /** Opens PocketSearch's settings (where routines are made). */
    data object OpenSettings : CardTap

    /** The saved parking spot on a map. */
    data class Navigate(val latitude: Double, val longitude: Double) : CardTap

    /** Forgets the saved parking spot, without opening the app. */
    data object ClearParking : CardTap

    /** Runs the routine with this [id], without opening the app. */
    data class RunRoutine(val id: String) : CardTap
}

/** A row of a card: [text], a smaller [secondary] line and what a tap does. */
data class CardLine(val text: String, val secondary: String? = null, val tap: CardTap? = null)

/** A button of a card. */
data class CardAction(val label: String, val tap: CardTap)

/** One card of the Pocket cards contract (docs/contracts/pocket-cards.md), before it becomes a Bundle. */
data class PocketCard(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val tap: CardTap? = null,
    val lines: List<CardLine> = emptyList(),
    val actions: List<CardAction> = emptyList(),
    val empty: String? = null,
)

/** The words on the cards, in the assistant's language. */
interface CardWords {
    val remindersTitle: String
    val noReminders: String

    /** The text of a reminder that has none. */
    val plainReminder: String
    val parkingTitle: String
    val noParking: String
    val navigate: String
    val clear: String
    val routinesTitle: String
    val noRoutines: String

    fun remindersCount(count: Int): String

    fun routinesCount(count: Int): String

    /** When a reminder goes off: "Today, 17:00", "Tomorrow, 9:00", "Mon 21 Dec, 9:00". */
    fun reminderAt(epochMillis: Long): String

    /** "Parked 14:20", or with the day when it wasn't today. */
    fun parkedAt(epochMillis: Long): String
}

/**
 * The cards PocketSearch offers PocketLauncher, built from what it keeps: the reminders still to
 * come, the parking spot and the routines. Each card is always offered, with an `empty` line when
 * there is nothing yet, so a card the user has pinned doesn't vanish when its data does.
 */
class PocketCardBuilder(private val words: CardWords) {

    /** Every card, in the order the contract's reply gives them. */
    fun build(reminders: List<Reminder>, spot: Parking.Spot?, routines: List<Routine>): List<PocketCard> =
        listOf(remindersCard(reminders), parkingCard(spot), routinesCard(routines))

    fun remindersCard(upcoming: List<Reminder>): PocketCard {
        val show = CardTap.Ask(SHOW_REMINDERS)
        return PocketCard(
            id = REMINDERS,
            title = words.remindersTitle,
            subtitle = upcoming.takeIf { it.isNotEmpty() }?.let { words.remindersCount(it.size) },
            tap = show,
            lines = upcoming.take(MAX_LINES).map { CardLine(it.text ?: words.plainReminder, words.reminderAt(it.at), show) },
            empty = words.noReminders,
        )
    }

    fun parkingCard(spot: Parking.Spot?): PocketCard = PocketCard(
        id = PARKING,
        title = words.parkingTitle,
        tap = CardTap.Ask(WHERE_CAR),
        lines = spot?.let { listOf(CardLine(words.parkedAt(it.time), tap = CardTap.Navigate(it.latitude, it.longitude))) }.orEmpty(),
        actions = spot?.let {
            listOf(
                CardAction(words.navigate, CardTap.Navigate(it.latitude, it.longitude)),
                CardAction(words.clear, CardTap.ClearParking),
            )
        }.orEmpty(),
        empty = words.noParking,
    )

    fun routinesCard(routines: List<Routine>): PocketCard {
        val usable = routines.filter { it.isUsable }
        return PocketCard(
            id = ROUTINES,
            title = words.routinesTitle,
            subtitle = usable.takeIf { it.isNotEmpty() }?.let { words.routinesCount(it.size) },
            tap = CardTap.OpenSettings,
            actions = usable.take(MAX_ACTIONS).map { CardAction(it.name, CardTap.RunRoutine(it.id)) },
            empty = words.noRoutines,
        )
    }

    companion object {
        const val REMINDERS = "reminders"
        const val PARKING = "parking"
        const val ROUTINES = "routines"

        /** What the contract allows a card to show. */
        const val MAX_LINES = 5
        const val MAX_ACTIONS = 4

        /** Requests PocketSearch understands, typed into the assistant by a tap. */
        const val SHOW_REMINDERS = "show my reminders"
        const val WHERE_CAR = "where did i park"
    }
}

/**
 * Whether [calling] is the phone's home app, given the package [home] that answered the home
 * intent: the contract's only reader. The chooser (`android`) means no default home app is set.
 */
fun isHomeApp(calling: String?, home: String?): Boolean = calling != null && home != null && home != "android" && calling == home
