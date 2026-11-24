package com.bestassistant.skills

import android.content.Context
import androidx.annotation.ArrayRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.bestassistant.device.TimeText
import com.fastsearch.R
import java.util.Locale

/**
 * The words skills say and show, in the assistant's language: on the phone, its resources
 * ([ResourceTexts]). Skills build every sentence from these, so what they say can be checked off the phone.
 */
interface Texts {
    /** The assistant's language, for dates and capital letters. */
    val locale: Locale

    fun get(@StringRes id: Int, vararg args: Any): String

    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String

    fun array(@ArrayRes id: Int): List<String>

    /** A time of day the way the phone's clock shows it: "7:30 PM" or "19:30". */
    fun clock(hour: Int, minute: Int): String
}

/** For reading aloud: "5 minutes", "1 hour and 30 minutes", "45 seconds". */
fun Texts.spokenDuration(totalSeconds: Int): String = TimeText.spokenDuration(
    totalSeconds,
    and = get(R.string.say_and),
    hours = { plural(R.plurals.spoken_hours, it, it) },
    minutes = { plural(R.plurals.spoken_minutes, it, it) },
    seconds = { plural(R.plurals.spoken_seconds, it, it) },
)

/** For showing: "5 min", "1 h 30 min", "45 s". */
fun Texts.duration(totalSeconds: Int): String = TimeText.duration(
    totalSeconds,
    hours = { get(R.string.duration_h, it) },
    minutes = { get(R.string.duration_min, it) },
    seconds = { get(R.string.duration_s, it) },
)

/** "Alex", "Alex and Sam", "Alex, Sam and Kim". */
fun Texts.list(items: List<String>): String =
    if (items.size == 1) items[0] else items.dropLast(1).joinToString(", ") + " ${get(R.string.say_and)} " + items.last()

/** [Texts] from this app's resources: [strings] in the assistant's language, the clock as [app]'s settings show it. */
class ResourceTexts(private val app: Context, private val strings: () -> Context) : Texts {

    override val locale: Locale get() = strings().resources.configuration.locales[0]

    override fun get(id: Int, vararg args: Any): String = strings().getString(id, *args)

    override fun plural(id: Int, count: Int, vararg args: Any): String = strings().resources.getQuantityString(id, count, *args)

    override fun array(id: Int): List<String> = strings().resources.getStringArray(id).toList()

    override fun clock(hour: Int, minute: Int): String = TimeText.clock(app, hour, minute)
}
