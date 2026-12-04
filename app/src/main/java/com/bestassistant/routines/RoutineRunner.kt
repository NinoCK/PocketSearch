package com.bestassistant.routines

import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.bestassistant.run.Surface
import com.bestassistant.run.sayAndWait
import com.bestassistant.skills.isInformation
import com.bestassistant.skills.needsContact
import com.fastsearch.FastSearchApp
import com.fastsearch.R
import com.fastsearch.data.Contact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Runs a routine's steps one after another, each the way PocketSearch runs that request on its
 * own: answers are read out (and waited for) before the next step starts, actions run in place,
 * and a step that opens an app opens it. A step PocketSearch doesn't understand, or that would
 * need a question answered, is skipped.
 */
class RoutineRunner(private val app: FastSearchApp, private val parse: (String) -> Command?) {

    private var job: Job? = null
    private var surface: RoutineSurface? = null

    val isRunning: Boolean get() = job?.isActive == true

    /**
     * Starts [routine]. [speak]: replies are read aloud (otherwise shown). [overlay] is the overlay
     * while it's open, for apps to open over, and null once it has closed; [done] runs on the main
     * thread at the end, with whether a step opened an app and whether the routine got to its end
     * (rather than being cancelled by a new request).
     */
    fun start(routine: Routine, speak: Boolean, overlay: () -> Surface?, done: (openedApp: Boolean, finished: Boolean) -> Unit) {
        job?.cancel()
        val surface = RoutineSurface(
            overlay,
            inBackground = ::startInBackground,
            speaks = speak,
            speak = { text, then -> app.speaker.speak(text, then) },
            showLong = { text -> Toast.makeText(app, text, Toast.LENGTH_LONG).show() },
        )
        this.surface = surface
        job = app.appScope.launch {
            var opened = false
            var finished = false
            try {
                for (text in routine.steps.map(String::trim).filter(String::isNotEmpty)) {
                    coroutineContext.ensureActive()
                    opened = runCatchingStep { runStep(text, surface) } || opened
                }
                finished = true
            } finally {
                withContext(NonCancellable + Dispatchers.Main) { done(opened, finished) }
            }
        }
    }

    /** One step that fails doesn't stop the others. */
    private suspend fun runCatchingStep(step: suspend () -> Boolean): Boolean = try {
        step()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Routine step failed", e)
        false
    }

    fun cancel() {
        job?.cancel()
        job = null
        surface = null
    }

    /** The user left: the steps that remain still run, without a word. */
    fun silence() {
        surface?.silence()
    }

    /** Runs one step; true when it opened an app. */
    private suspend fun runStep(text: String, surface: Surface): Boolean {
        val command = parse(text)
        if (command == null || command is Command.Routine) {
            Log.i(TAG, "Skipped a step that isn't a request: $text")
            return false
        }
        if (command.isInformation(app.skills)) {
            val answer = app.infoReplies.now(command)
            withContext(Dispatchers.Main) { surface.sayAndWait(answer) }
            return false
        }
        var contact: Contact? = null
        if (command.needsContact(app.skills)) {
            contact = contactFor(command)
            if (contact == null) {
                withContext(Dispatchers.Main) { surface.sayAndWait(app.localized.getString(R.string.error_no_number)) }
                return false
            }
        }
        // On the main thread, where the overlay runs its requests too.
        return withContext(Dispatchers.Main) { app.executor.executeAndWait(command, contact, surface) }
    }

    private suspend fun contactFor(command: Command): Contact? {
        val who = when (command) {
            is Command.Call -> command.who
            is Command.Message -> command.who
            is Command.ShareLocation -> command.who
            else -> return null
        }
        return app.contacts.search(who).firstOrNull { it.number != null }
    }

    /** Once the overlay has closed, an app opens from the background, in a task of its own. */
    private fun startInBackground(intents: List<Intent>): Boolean =
        intents.any { intent -> runCatching { app.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
}

/**
 * Where a routine's steps show. Replies are read out and waited for ([speaks]), or shown for a
 * while instead; an app opens over the overlay while it's open and from the background once it
 * has closed. Nothing else is shown and the overlay isn't closed after a step, and a step that
 * asks a question is skipped: a routine can't wait for an answer ("remind me" without a time).
 */
internal class RoutineSurface(
    private val overlay: () -> Surface?,
    private val inBackground: (List<Intent>) -> Boolean,
    private val speaks: Boolean,
    private val speak: (String, () -> Unit) -> Unit,
    private val showLong: (String) -> Unit,
) : Surface {

    private var silenced = false

    /** What waits for the reply being said. */
    private var saying: (() -> Unit)? = null

    /** Says nothing from now on; a reply cut off counts as said, so the next step doesn't wait for it. */
    fun silence() {
        silenced = true
        val waiting = saying
        saying = null
        waiting?.invoke()
    }

    override fun start(intents: List<Intent>): Boolean = overlay()?.start(intents) ?: inBackground(intents)

    override fun say(text: String?, then: (() -> Unit)?) {
        val done = then ?: {}
        when {
            text.isNullOrBlank() || silenced -> done()
            speaks -> {
                saying = done
                speak(text) {
                    saying = null
                    done()
                }
            }
            else -> {
                showLong(text)
                done()
            }
        }
    }

    override fun show(text: String) = Unit

    override fun ask(question: Step.Ask) {
        Log.i(TAG, "Skipped a step that asks a question")
    }

    override fun done() = Unit
}

private const val TAG = "Routine"
