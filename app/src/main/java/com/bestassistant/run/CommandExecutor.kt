package com.bestassistant.run

import android.content.Intent
import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.fastsearch.data.Contact
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume

/**
 * Runs what a command comes to (its [Step]) the same way wherever the request came from: the
 * overlay, which doesn't wait for replies, or a routine, which waits for each before its next step.
 * What a step needs from the screen goes through a [Surface]; this decides what that is.
 *
 * [plan] works out a command's step and [reply] what's said once it ran. [scope] outlives any
 * surface: what a step does afterwards (starting the song once the music app is up) runs there.
 */
class CommandExecutor(
    private val plan: (Command, Contact?) -> Step,
    private val reply: (Command, Contact?) -> String?,
    private val scope: CoroutineScope,
    /** How long a quick online lookup (the artist's Spotify page) may take before the plain intents are used. */
    private val lookupTimeoutMs: Long = 3_000,
    /** What's shown and said when no app takes the intents. */
    private val noApp: () -> String? = { null },
    /** Where a surface is used: the main thread (looked up only when needed, so plain JVM tests never touch it). */
    private val main: () -> CoroutineContext = { Dispatchers.Main.immediate },
) {

    /**
     * Runs [command] without waiting for its replies, as the overlay does. Whatever takes a moment
     * (a lookup, a remote step) carries on in [within], on its thread: the overlay passes its own
     * scope, so closing it drops what it was still waiting for. Without one, it's the app's scope,
     * on the main thread, where the surface is used.
     */
    fun execute(command: Command, contact: Contact?, surface: Surface, within: CoroutineScope = CoroutineScope(scope.coroutineContext + main())) {
        // Undispatched: a step that needn't wait (most of them) is done before this returns.
        within.launch(start = CoroutineStart.UNDISPATCHED) { run(command, contact, surface, wait = false) }
    }

    /**
     * Runs [command] and waits until its reply has been said, as a routine does; true when an app
     * was opened. Call it on the main thread, where the surface is used (as [RoutineRunner][com.bestassistant.routines.RoutineRunner] does).
     */
    suspend fun executeAndWait(command: Command, contact: Contact?, surface: Surface): Boolean =
        run(command, contact, surface, wait = true)

    /**
     * Confirms a step that came from no command of its own: the answer to a question, or what an
     * integration made of a request nothing else understood. Only what's done, failed or asked is
     * taken up; a step that would still open an app or wait is left alone, as it always has been.
     */
    suspend fun finish(step: Step, surface: Surface) = settle(step, null, null, surface, wait = false)

    private suspend fun run(command: Command, contact: Contact?, surface: Surface, wait: Boolean): Boolean {
        val step = plan(command, contact)
        // Feedback that the request was taken, before anything that takes a moment.
        if (step is Step.Launch || step is Step.Remote) surface.acknowledge()
        return follow(step, command, contact, surface, wait)
    }

    private suspend fun follow(step: Step, command: Command, contact: Contact?, surface: Surface, wait: Boolean): Boolean = when (step) {
        is Step.Launch -> launchStep(step, lookedUp(step) + step.intents, command, contact, surface, wait)
        // Some open an app with what they found ("send alex my location" opens Messages).
        is Step.Remote -> follow(step.run(), command, contact, surface, wait)
        is Step.Done, is Step.Failed, is Step.Ask -> {
            settle(step, command, contact, surface, wait)
            false
        }
    }

    /** Better intents found online, tried first; slow or offline, there are none. */
    private suspend fun lookedUp(step: Step.Launch): List<Intent> =
        step.lookup?.let { lookup -> withTimeoutOrNull(lookupTimeoutMs) { lookup() } }.orEmpty()

    private suspend fun launchStep(
        step: Step.Launch,
        intents: List<Intent>,
        command: Command,
        contact: Contact?,
        surface: Surface,
        wait: Boolean,
    ): Boolean {
        if (!surface.start(intents)) {
            val text = noApp()
            text?.let(surface::show)
            say(surface, text, wait)
            return false
        }
        step.then?.let { then -> scope.launch { then() } }
        say(surface, step.spoken ?: reply(command, contact), wait)
        step.confirmation?.let { confirmation ->
            // Clock intents with EXTRA_SKIP_UI show nothing: confirm, and close.
            surface.show(confirmation)
            surface.done()
        }
        return true
    }

    /** A step that ran in-process (or failed) is confirmed, aloud and on screen; a question is asked. */
    private suspend fun settle(step: Step, command: Command?, contact: Contact?, surface: Surface, wait: Boolean) {
        when (step) {
            is Step.Done -> {
                surface.acknowledge()
                step.confirmation?.let(surface::show)
                say(surface, step.spoken ?: command?.let { reply(it, contact) }, wait)
                surface.done()
            }
            is Step.Failed -> {
                surface.show(step.message)
                say(surface, step.message, wait)
            }
            is Step.Ask -> surface.ask(step)
            is Step.Launch, is Step.Remote -> Unit
        }
    }

    private suspend fun say(surface: Surface, text: String?, wait: Boolean) {
        if (wait) surface.sayAndWait(text) else surface.say(text)
    }
}

/**
 * Says [text] here and waits until it has been said (or shown). A reply that gets interrupted never
 * reports back, so this doesn't wait for it forever.
 */
internal suspend fun Surface.sayAndWait(text: String?) {
    withTimeoutOrNull(SPEECH_BASE_MS + (text?.length ?: 0) * SPEECH_PER_CHAR_MS) {
        suspendCancellableCoroutine { said -> say(text) { if (said.isActive) said.resume(Unit) } }
    }
}

private const val SPEECH_BASE_MS = 6_000L
private const val SPEECH_PER_CHAR_MS = 110L
