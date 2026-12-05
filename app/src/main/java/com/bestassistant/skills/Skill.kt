package com.bestassistant.skills

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.fastsearch.data.Contact
import kotlin.reflect.KClass

/** What a command needs before it can run: a permission, or access the user grants in settings. */
enum class Requirement {
    LOCATION,

    /** With [LOCATION]: the approximate one is streets away from the car. Asked for, but not insisted on. */
    PRECISE_LOCATION,
    CALENDAR_READ, CALENDAR_WRITE, CALL_LOG, NOTIFICATIONS, MEDIA_SESSION, CONTACT,
}

/** How a command behaves on screen and on Enter. */
enum class Kind {
    /** Does something on its own when the user presses Enter. */
    ACTION,

    /** An answer shown on screen and read out on Enter. */
    INFORMATION,

    /** Only meaningful once a contact has been found for it ("call mom"). */
    NEEDS_CONTACT,

    /** Narrows the app results; runs as the top app. */
    OPEN_APP,
}

/**
 * One capability, in one place: which [matchers] find its command, what it needs, how it runs
 * ([plan]) and what PocketSearch says about it ([reply], [answer]).
 */
interface Skill<C : Command> {
    val id: String
    val type: KClass<C>
    val matchers: List<Matcher>
    val kind: Kind

    fun needs(c: C): Set<Requirement>

    fun plan(c: C, contact: Contact?): Step

    /** What is said once [c] has run. */
    fun reply(c: C, contact: Contact?): String?

    /** For an information request: the spoken answer, looked up now (as in a routine). */
    suspend fun answer(c: C): String? = null
}
