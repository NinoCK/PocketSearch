package com.bestassistant.skills

import android.content.Context
import com.bestassistant.device.TimeText
import com.fastsearch.R
import java.util.Locale

/**
 * The words skills say: the app's strings in the assistant's language, and times the way the
 * user's clock shows them. An interface so what skills say can be checked off the phone.
 */
interface Texts {
    val locale: Locale

    fun get(id: Int, vararg args: Any): String

    fun plural(id: Int, count: Int, vararg args: Any): String

    fun array(id: Int): List<String>

    /** "15:00", or "3:00 PM" on a 12-hour clock. */
    fun clock(hour: Int, minute: Int): String
}

/** [Texts] from the app's resources; [strings] are the resources in the assistant's language. */
class ResourceTexts(private val strings: () -> Context) : Texts {
    override val locale: Locale get() = strings().resources.configuration.locales[0]

    override fun get(id: Int, vararg args: Any): String = if (args.isEmpty()) strings().getString(id) else strings().getString(id, *args)

    override fun plural(id: Int, count: Int, vararg args: Any): String = strings().resources.getQuantityString(id, count, *args)

    override fun array(id: Int): List<String> = strings().resources.getStringArray(id).toList()

    override fun clock(hour: Int, minute: Int): String = TimeText.clock(strings(), hour, minute)
}

/** "a", "a and b", "a, b and c". */
fun Texts.list(items: List<String>): String = when (items.size) {
    1 -> items[0]
    else -> items.dropLast(1).joinToString(", ") + " ${get(R.string.say_and)} " + items.last()
}
