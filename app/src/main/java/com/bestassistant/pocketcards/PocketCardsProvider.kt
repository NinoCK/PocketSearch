package com.bestassistant.pocketcards

import android.app.PendingIntent
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.bestassistant.device.TimeText
import com.fastsearch.R
import com.fastsearch.assist.AssistActivity
import com.fastsearch.data.SpeechMode
import com.fastsearch.fastSearch
import com.fastsearch.settings.SettingsActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * PocketSearch's side of the Pocket cards contract, version 1 (docs/contracts/pocket-cards.md):
 * the reminders still to come, the parking spot and the routines, as data PocketLauncher draws in
 * its panel. Only the phone's home app may call it, and it answers an empty list when the user has
 * turned the cards off in PocketSearch's settings.
 */
class PocketCardsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_CARDS) return null
        val context = context ?: return null
        val home = context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName
        if (!isHomeApp(callingPackage, home)) throw SecurityException("Pocket cards are only offered to the home app")
        val app = context.fastSearch
        val cards = if (app.preferences.settings.value.pocketCards) {
            val words = ResourceCardWords(app.localized)
            PocketCardBuilder(words).build(app.reminders.upcoming(), app.parking.spot(), app.routines.all.value)
        } else {
            emptyList()
        }
        return PocketCardsBundles(context).reply(cards)
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0

    companion object {
        private const val METHOD_CARDS = "cards"

        /** The contract's version this provider speaks. */
        const val VERSION = 1

        /** Tells PocketLauncher, if it's showing the cards, that what they show has changed. */
        fun notifyChanged(context: Context) {
            context.contentResolver.notifyChange(Uri.parse("content://${context.packageName}.pocketcards/cards"), null)
        }
    }
}

/** Turns the [PocketCard]s into the contract's Bundles, their taps into explicit, immutable `PendingIntent`s. */
internal class PocketCardsBundles(private val context: Context) {

    /** A request code that is new for every card, row and button of the reply. */
    private var codes = 0

    fun reply(cards: List<PocketCard>): Bundle = Bundle().apply {
        putInt("version", PocketCardsProvider.VERSION)
        putParcelableArrayList("cards", ArrayList(cards.map(::card)))
    }

    private fun card(card: PocketCard) = Bundle().apply {
        putString("id", card.id)
        putString("title", card.title)
        card.subtitle?.let { putString("subtitle", it) }
        card.tap?.let { putParcelable("intent", pending(it)) }
        if (card.lines.isNotEmpty()) putParcelableArrayList("lines", ArrayList(card.lines.map(::line)))
        if (card.actions.isNotEmpty()) putParcelableArrayList("actions", ArrayList(card.actions.map(::action)))
        card.empty?.let { putString("empty", it) }
    }

    private fun line(line: CardLine) = Bundle().apply {
        putString("text", line.text)
        line.secondary?.let { putString("secondary", it) }
        line.tap?.let { putParcelable("intent", pending(it)) }
    }

    private fun action(action: CardAction) = Bundle().apply {
        putString("label", action.label)
        putParcelable("intent", pending(action.tap))
    }

    /**
     * Each tap has a data URI of its own as well as a request code: a `PendingIntent` is told apart
     * by its intent without the extras, so two routines' buttons would otherwise be the same one.
     */
    private fun pending(tap: CardTap): PendingIntent {
        val code = ++codes
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return when (tap) {
            is CardTap.Ask -> PendingIntent.getActivity(
                context, code,
                Intent(ASSIST_ACTION).setClass(context, AssistActivity::class.java)
                    .setData(Uri.parse("pocketsearch-card:ask/" + Uri.encode(tap.query)))
                    .putExtra(SearchManager.QUERY, tap.query),
                flags,
            )
            CardTap.OpenSettings -> PendingIntent.getActivity(context, code, Intent(context, SettingsActivity::class.java), flags)
            is CardTap.Navigate -> {
                val at = String.format(Locale.ROOT, "%.6f,%.6f", tap.latitude, tap.longitude)
                val label = Uri.encode(context.fastSearch.localized.getString(R.string.parking_label))
                PendingIntent.getActivity(context, code, Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at($label)")), flags)
            }
            CardTap.ClearParking -> broadcast(code, CardActionReceiver.ACTION_CLEAR_PARKING, "parking", flags)
            is CardTap.RunRoutine -> broadcast(code, CardActionReceiver.ACTION_RUN_ROUTINE, "routine/" + Uri.encode(tap.id), flags)
        }
    }

    private fun broadcast(code: Int, action: String, path: String, flags: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code,
        Intent(action).setClass(context, CardActionReceiver::class.java).setData(Uri.parse("pocketsearch-card:$path")),
        flags,
    )

    private companion object {
        /** The action the assistant's overlay answers to; it prefills the query. */
        const val ASSIST_ACTION = "com.fastsearch.action.SEARCH"
    }
}

/**
 * The buttons of a card that work without opening PocketSearch: clearing the parking spot and
 * running a routine. Not exported; only the `PendingIntent`s handed to PocketLauncher reach it.
 */
class CardActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.fastSearch
        when (intent.action) {
            ACTION_CLEAR_PARKING -> app.parking.clear()
            ACTION_RUN_ROUTINE -> {
                val id = intent.data?.lastPathSegment ?: return
                val routine = app.routines.all.value.firstOrNull { it.id == id && it.isUsable } ?: return
                // No overlay is open: replies are read out if the user has them always spoken, else shown.
                val speak = app.preferences.settings.value.speech == SpeechMode.ALWAYS
                app.routineRunner.start(routine, speak, overlay = { null }, done = { _, _ -> })
            }
        }
    }

    companion object {
        const val ACTION_CLEAR_PARKING = "com.bestassistant.pocketcards.CLEAR_PARKING"
        const val ACTION_RUN_ROUTINE = "com.bestassistant.pocketcards.RUN_ROUTINE"
    }
}

/** The card words from the app's strings, with times as the phone's clock shows them. */
class ResourceCardWords(private val context: Context) : CardWords {

    override val remindersTitle get() = context.getString(R.string.card_reminders_title)
    override val noReminders get() = context.getString(R.string.card_no_reminders)
    override val plainReminder get() = context.getString(R.string.cmd_reminder_plain)
    override val parkingTitle get() = context.getString(R.string.card_parking_title)
    override val noParking get() = context.getString(R.string.cmd_no_parking)
    override val navigate get() = context.getString(R.string.card_navigate)
    override val clear get() = context.getString(R.string.card_clear)
    override val routinesTitle get() = context.getString(R.string.card_routines_title)
    override val noRoutines get() = context.getString(R.string.card_no_routines)

    override fun remindersCount(count: Int): String = context.resources.getQuantityString(R.plurals.cmd_reminders_count, count, count)

    override fun routinesCount(count: Int): String = context.resources.getQuantityString(R.plurals.card_routines_count, count, count)

    override fun reminderAt(epochMillis: Long): String {
        val at = zoned(epochMillis)
        val clock = TimeText.clock(context, at)
        return when {
            at.toLocalDate() == LocalDate.now() -> context.getString(R.string.cmd_reminder_today, clock)
            at.toLocalDate() == LocalDate.now().plusDays(1) -> context.getString(R.string.cmd_reminder_tomorrow, clock)
            else -> dated(at, clock)
        }
    }

    override fun parkedAt(epochMillis: Long): String {
        val at = zoned(epochMillis)
        val clock = TimeText.clock(context, at)
        return context.getString(R.string.cmd_parked_at, if (at.toLocalDate() == LocalDate.now()) clock else dated(at, clock))
    }

    private fun zoned(epochMillis: Long): ZonedDateTime = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())

    private fun dated(at: ZonedDateTime, clock: String) = "${at.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))}, $clock"
}
