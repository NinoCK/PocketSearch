package com.bestassistant.skills.people

import android.content.Intent
import android.net.Uri
import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.Texts
import com.bestassistant.skills.skillOf
import com.bestassistant.weather.DeviceLocation
import java.util.Locale

/**
 * Calling and texting people, through the dialer and the messaging app (the user presses call or
 * send). "Call mom" and the like run once a contact with a number has been found for them.
 */
class PeopleSkills(texts: Texts, private val location: DeviceLocation) {

    val words = PeopleWords(texts)

    val shareLocation = skillOf<Command.ShareLocation>(
        "share_location",
        kind = Kind.NEEDS_CONTACT,
        matchers = listOf(CommandParser.matcher("shareLocation")),
        needs = setOf(Requirement.LOCATION),
        reply = { c, contact -> words.shareLocationReply(contact?.name ?: c.who) },
    ) { _, contact ->
        val number = contact?.number
        when {
            contact == null || number == null -> Step.Failed(words.noNumber())
            !location.hasPermission() -> Step.Failed(words.noLocationAccess())
            else -> Step.Remote { shareLocation(contact.name, number) }
        }
    }

    val call = skillOf<Command.Call>(
        "call",
        kind = Kind.NEEDS_CONTACT,
        matchers = listOf(CommandParser.matcher("call")),
        reply = { c, contact -> words.callReply(c, contact) },
    ) { _, contact ->
        contact?.number?.let { number -> Step.Launch(listOf(dial(number))) } ?: Step.Failed(words.noNumber())
    }

    val dialNumber = skillOf<Command.DialNumber>("dial_number", reply = { c, _ -> words.dialReply(c) }) { c, _ ->
        Step.Launch(listOf(dial(c.number)))
    }

    val message = skillOf<Command.Message>(
        "message",
        kind = Kind.NEEDS_CONTACT,
        matchers = listOf(CommandParser.matcher("message")),
        reply = { c, contact -> words.messageReply(c, contact) },
    ) { c, contact ->
        contact?.number?.let { number ->
            Step.Launch(listOf(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).apply { c.body?.let { putExtra("sms_body", it) } }))
        } ?: Step.Failed(words.noNumber())
    }

    /** In the order their matchers are asked: "send alex my location" before "send alex ...". */
    val all: List<Skill<*>> = listOf(shareLocation, call, dialNumber, message)

    private fun dial(number: String) = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))

    /** A text message to [number] with a map link to where the phone is; the user sends it. */
    private suspend fun shareLocation(name: String, number: String): Step {
        val here = location.precise() ?: location.current() ?: return Step.Failed(words.noFix())
        val link = String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", here.latitude, here.longitude)
        return Step.Launch(
            listOf(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", words.locationMessage(link))),
            spoken = words.shareLocationReply(name),
        )
    }
}
