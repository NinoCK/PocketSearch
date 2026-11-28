package com.bestassistant.skills.people

import com.bestassistant.commands.Command
import com.bestassistant.skills.Texts
import com.fastsearch.R
import com.fastsearch.data.Contact

/** What calling, texting and sending someone your location say: to the contact found, else by the name the user said. */
class PeopleWords(private val texts: Texts) {

    private fun s(id: Int, vararg args: Any): String = texts.get(id, *args)

    fun noNumber(): String = s(R.string.error_no_number)

    fun noLocationAccess(): String = s(R.string.error_location_permission)

    fun noFix(): String = s(R.string.error_no_fix)

    fun callReply(c: Command.Call, contact: Contact?): String = s(R.string.say_call, contact?.name ?: c.who)

    /** The number read digit by digit. */
    fun dialReply(c: Command.DialNumber): String = s(R.string.say_dial, c.number.toCharArray().joinToString(" "))

    fun messageReply(c: Command.Message, contact: Contact?): String {
        val name = contact?.name ?: c.who
        val body = c.body
        return if (body != null) s(R.string.say_message_body, name, body) else s(R.string.say_message, name)
    }

    fun shareLocationReply(name: String): String = s(R.string.say_share_location, name)

    /** The text that carries the map [link]. */
    fun locationMessage(link: String): String = s(R.string.share_location_body, link)
}
