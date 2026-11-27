package com.bestassistant.skills.people

import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.bestassistant.skills.StringsXml
import com.bestassistant.skills.assertPhrases
import com.bestassistant.skills.assertSearches
import com.bestassistant.skills.replyTo
import com.bestassistant.skills.unused
import com.fastsearch.data.Contact
import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleSkillsTest {

    private val people = PeopleSkills(StringsXml(), unused())

    private val alex = Contact(1, "alex", "Alex Smith", null, "+15551234567", starred = false)
    private val noNumber = alex.copy(number = null)

    @Test
    fun phrases() = assertPhrases(
        people.all,
        mapOf(
            "send alex my location" to Command.ShareLocation("alex"),
            "send my location to alex" to Command.ShareLocation("alex"),
            "tell mom where I am" to Command.ShareLocation("mom"),
            "share my location with dad" to Command.ShareLocation("dad"),
            "call mom" to Command.Call("mom"),
            "call alex smith on mobile" to Command.Call("alex smith"),
            "call mom back" to Command.Call("mom"),
            "call +1 555 123 4567" to Command.DialNumber("+15551234567"),
            "text alex saying on my way" to Command.Message("alex", "on my way"),
            "send a message to mom" to Command.Message("mom", null),
        ),
    )

    @Test
    fun nearMisses() = assertSearches("kotlin coroutines", "where is the liver")

    @Test
    fun replies() {
        assertEquals("Calling Alex Smith.", people.call.replyTo(Command.Call("alex"), alex))
        assertEquals("Calling mom.", people.call.replyTo(Command.Call("mom")))
        assertEquals("Calling 5 5 5 1 2.", people.dialNumber.replyTo(Command.DialNumber("55512")))
        assertEquals(
            "A message to Alex Smith that reads: on my way. Simply tap send.",
            people.message.replyTo(Command.Message("alex", "on my way"), alex),
        )
        assertEquals("Composing a message to mom.", people.message.replyTo(Command.Message("mom", null)))
        assertEquals("A message to Alex Smith with your location. Simply tap send.", people.shareLocation.replyTo(Command.ShareLocation("alex"), alex))
        assertEquals("I'm here: https://maps.google.com/?q=1,2", people.words.locationMessage("https://maps.google.com/?q=1,2"))
    }

    @Test
    fun withoutANumber() {
        val failed = Step.Failed("No phone number for this contact")
        assertEquals(failed, people.call.plan(Command.Call("alex"), noNumber))
        assertEquals(failed, people.message.plan(Command.Message("alex", "hi"), null))
        assertEquals(failed, people.shareLocation.plan(Command.ShareLocation("alex"), noNumber))
    }
}
