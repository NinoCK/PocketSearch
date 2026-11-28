package com.bestassistant.run

import android.content.Intent
import com.bestassistant.integration.Step

/**
 * Where a command's outcome shows: the overlay while it's open, or the background for a routine.
 * The [CommandExecutor] decides what happens when a step runs; a surface only knows how to do it
 * there (which context starts an app, whether replies are read aloud, what a confirmation looks like).
 */
interface Surface {
    /** Starts the first of [intents] that some app takes; true when one started. */
    fun start(intents: List<Intent>): Boolean

    /** Says [text] if replies are read aloud here; [then] runs once it has been said, or straight away. */
    fun say(text: String?, then: (() -> Unit)? = null)

    /** Shows [text] briefly, for a confirmation or a failure. */
    fun show(text: String)

    /** Asks [question] and listens for what the user says next. */
    fun ask(question: Step.Ask)

    /** The request is done: the overlay can close. */
    fun done()

    /** A touch of feedback that a request was taken (the overlay's haptic); nothing by default. */
    fun acknowledge() = Unit
}
