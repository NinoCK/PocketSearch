package com.fastsearch.assist

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.speech.SpeechRecognizer
import androidx.compose.ui.geometry.Rect
import com.bestassistant.commands.Command
import com.bestassistant.commands.MediaAction
import com.bestassistant.integration.Step
import com.bestassistant.media.MusicPause
import com.bestassistant.routines.Routine
import com.bestassistant.run.CommandExecutor
import com.bestassistant.run.CommandPermissions
import com.bestassistant.run.InfoReplies
import com.bestassistant.skills.SkillRegistry
import com.bestassistant.skills.isInformation
import com.bestassistant.skills.needsContact
import com.bestassistant.skills.usesMediaSession
import com.bestassistant.run.Surface
import com.bestassistant.wake.WakePhrase
import com.fastsearch.FastSearchApp
import com.fastsearch.R
import com.fastsearch.assist.ui.SearchActions
import com.fastsearch.data.AppEntry
import com.fastsearch.data.AppSettings
import com.fastsearch.data.Contact
import com.fastsearch.data.SpeechMode
import com.fastsearch.search.Calculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** A question PocketSearch asked back ("When should I remind you?"), and when ([SystemClock.uptimeMillis]). */
data class AskedQuestion(val step: Step.Ask, val at: Long)

/**
 * One overlay's conversation: listening, what was heard, a question asked back and its answer, and
 * what is done with a request, spoken, typed or tapped (it is the screen's [SearchActions]), aloud
 * or not. The [overlay] shows it and starts apps; the [assistant] speaks and runs commands. The
 * pending [question] is held by the view model, so it outlives the activity being recreated (a
 * rotation while PocketSearch waits for "at 5 pm").
 */
class VoiceSession(
    private val overlay: Overlay,
    private val assistant: Assistant,
    private val question: MutableStateFlow<AskedQuestion?>,
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::uptimeMillis,
) : SearchActions {

    /** What only the overlay can do: its search bar, its microphone, its window, its permission prompts. */
    interface Overlay {
        /** What's in the search bar. */
        val text: String

        /** Puts what was heard in the search bar. */
        fun showHeard(text: String)

        val canListen: Boolean
        val listening: Boolean
        fun hasMicrophone(): Boolean
        fun askForMicrophone()
        fun startRecognizer()
        fun stopRecognizer()
        fun cancelRecognizer()

        /** Asks for [permissions], then runs [then] whatever the answer. */
        fun askFor(permissions: List<String>, then: () -> Unit)

        /** Starts the first of [intents] some app takes, growing out of [bounds]; true when one started. */
        fun startFirst(intents: List<Intent>, bounds: Rect?): Boolean
        fun start(intent: Intent, bounds: Rect?)

        /** Opens [entry] (or its app info) growing out of [bounds], or says it couldn't. */
        fun openApp(entry: AppEntry, bounds: Rect?)
        fun openAppInfo(entry: AppEntry, bounds: Rect?)
        fun openSettings()
        fun copyText(text: String)
        fun requestContactsPermission()
        fun requestLocationPermission()
        fun haptic()
        fun toast(message: Int)
        fun toastText(message: String)

        /** Closes the overlay (it animates out). */
        fun close()

        /** On its way out: nothing new starts listening. */
        val closing: Boolean

        /** Destroyed: apps can no longer open over it. */
        val gone: Boolean
    }

    /** What the app does for the conversation. */
    interface Assistant {
        val settings: AppSettings
        var askedForMicrophone: Boolean
        val executor: CommandExecutor
        val replies: InfoReplies

        /** Which skill serves each command: what it is (an answer, an action) and what it needs. */
        val skills: SkillRegistry
        val permissions: CommandPermissions
        fun parse(text: String): Command?
        fun speak(text: String, then: (() -> Unit)?)

        /** Stops what's being said, and a routine still running: the user is about to ask for something else. */
        fun hush()

        /** Stops what's being said; a routine still running carries on silently. */
        fun quiet()
        fun pauseMusic()
        fun resumeMusic()

        /** The request itself decided what plays: leave the music as it is. */
        fun forgetMusic()
        fun hasMediaAccess(): Boolean
        fun mediaAccessIntent(): Intent
        fun uninstallIntent(entry: AppEntry): Intent
        fun routine(name: String): Routine?
        fun runRoutine(routine: Routine, speak: Boolean, overlay: () -> Surface?, done: (openedApp: Boolean, finished: Boolean) -> Unit)
        val appsLoaded: Boolean
        val takesUnknown: Boolean
        suspend fun tryIntegrations(text: String): Step?
        fun string(id: Int, vararg args: Any): String
        fun forApp(label: String): String
        fun forNoApp(name: String): String
        fun forNothing(query: String): String
        fun forCalculation(result: Calculator.Result): String
    }

    /** The current results, for replies that read from them (weather, Wikipedia). */
    private var latest = SearchUiState()

    /** The text of the last voice request: replies to it are spoken even in "voice only" mode. */
    private var voiceQuery: String? = null

    /** An answer that was asked for (Enter, or voice) but whose data is still loading. */
    private var pendingAnswer: Command? = null

    /** A spoken query waiting for its results, so a recognised command can run hands-free. */
    private var pendingSpoken: String? = null
    private var pendingSpokenAt = 0L

    /** The text the recognizer last put in the search bar; any other change means the user typed. */
    private var voiceText: String? = null

    /** The overlay is gone (recreated, or closed): what finishes afterwards doesn't reach for it. */
    private var closed = false

    private val isVoiceRequest: Boolean get() = voiceQuery != null && latest.query == voiceQuery

    /** Whether the user's speech setting has replies to this request read aloud. */
    private val speaks: Boolean
        get() = when (assistant.settings.speech) {
            SpeechMode.ALWAYS -> true
            SpeechMode.VOICE_ONLY -> isVoiceRequest
            SpeechMode.OFF -> false
        }

    /** Reads [text] aloud if the user's speech setting allows it for this request; [then] runs after it either way. */
    fun say(text: String?, then: (() -> Unit)? = null) {
        if (text != null && speaks) assistant.speak(text, then) else then?.invoke()
    }

    /** The user closed the overlay or went somewhere else: nobody is listening any more. */
    fun left() {
        pendingAnswer = null
        pendingSpoken = null
        question.value = null
        assistant.quiet()
    }

    /** The overlay is gone; a new one (after a rotation) gets a session of its own. */
    fun close() {
        closed = true
    }

    // region Results

    /** New results on screen: an answer or a spoken request may have been waiting for them. */
    fun onState(state: SearchUiState) {
        latest = state
        answerWhenReady(state)
        runPendingSpoken(state, assistant.settings.runSpokenCommands)
    }

    /** Speaks a weather or Wikipedia answer once its data has arrived, if the user asked for it. */
    private fun answerWhenReady(state: SearchUiState) {
        val pending = pendingAnswer ?: return
        if (state.command != pending) {
            pendingAnswer = null // the question changed
            return
        }
        val reply = assistant.replies.fromLoaded(pending, state) ?: return
        pendingAnswer = null
        say(reply)
    }

    /**
     * After voice input, act on the request without waiting for Enter: run a recognised command,
     * read out an answer, or open the app that was asked for. Call and message commands wait until
     * their contact has been found.
     */
    private fun runPendingSpoken(state: SearchUiState, enabled: Boolean) {
        val pending = pendingSpoken ?: return
        if (now() - pendingSpokenAt > SPOKEN_TIMEOUT_MS) {
            pendingSpoken = null
            assistant.resumeMusic()
            return
        }
        if (state.query != pending) return
        val hit = state.topHit
        val command = state.command
        when {
            hit is TopHit.Run || hit is TopHit.Reach -> {
                pendingSpoken = null
                if (enabled) perform(hit, null)
            }
            hit is TopHit.Info -> {
                pendingSpoken = null
                perform(hit, null)
            }
            command?.needsContact(assistant.skills) == true -> Unit // still looking up the person
            hit is TopHit.App && command is Command.OpenApp -> {
                pendingSpoken = null
                if (enabled) {
                    say(assistant.forApp(hit.entry.label))
                    overlay.openApp(hit.entry, null)
                }
            }
            // Right after a cold start (the wake word) the app list may still be loading.
            command is Command.OpenApp && !assistant.appsLoaded -> Unit
            command is Command.OpenApp -> {
                pendingSpoken = null
                // "open the garage door" may be for Home Assistant rather than an app.
                if (enabled) offerToIntegrations(state.query) { say(assistant.forNoApp(command.name)) }
            }
            hit is TopHit.Calculation -> {
                pendingSpoken = null
                say(assistant.forCalculation(hit.result))
            }
            else -> {
                // Nothing this assistant knows how to do: an integration (Home Assistant) may, else say so and leave the results on screen.
                pendingSpoken = null
                if (command == null) {
                    if (enabled) {
                        offerToIntegrations(state.query) { say(assistant.forNothing(state.query)) }
                    } else {
                        say(assistant.forNothing(state.query))
                    }
                }
            }
        }
        // Handled without running a command (a command already decided about the music itself).
        if (pendingSpoken == null) assistant.resumeMusic()
    }

    // endregion

    // region Running requests

    /** What Enter (or a spoken request) does with the top result. */
    fun perform(hit: TopHit, bounds: Rect?) {
        when (hit) {
            is TopHit.App -> launchApp(hit.entry, bounds)
            is TopHit.Calculation -> {
                copy(hit.result.plain)
                say(assistant.forCalculation(hit.result))
            }
            is TopHit.Url -> openUrl(hit.url, bounds)
            is TopHit.ContactHit -> openContact(hit.contact, bounds)
            is TopHit.Web -> webSearch(hit.query, bounds)
            is TopHit.Run -> run(hit.command, null, bounds)
            is TopHit.Reach -> run(hit.command, hit.contact, bounds)
            is TopHit.Info -> run(hit.command, null, bounds)
        }
    }

    // What the screen's buttons do.

    override fun runCommand(command: Command, contact: Contact?, bounds: Rect?) = run(command, contact, bounds)
    // Going somewhere else by hand leaves PocketSearch: an answer still being read out stops.
    override fun launchApp(entry: AppEntry, bounds: Rect?) {
        left()
        overlay.openApp(entry, bounds)
    }

    override fun appInfo(entry: AppEntry, bounds: Rect?) {
        left()
        overlay.openAppInfo(entry, bounds)
    }

    override fun uninstall(entry: AppEntry) = leaveFor(assistant.uninstallIntent(entry), null)
    override fun openContact(contact: Contact, bounds: Rect?) = leaveFor(Intent(Intent.ACTION_VIEW, contact.lookupUri), bounds)

    private fun leaveFor(intent: Intent, bounds: Rect?) {
        left()
        overlay.start(intent, bounds)
    }

    override fun call(contact: Contact, bounds: Rect?) {
        val number = contact.number ?: return
        leaveFor(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), bounds)
    }

    override fun message(contact: Contact, bounds: Rect?) {
        val number = contact.number ?: return
        leaveFor(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)), bounds)
    }

    override fun copy(text: String) = overlay.copyText(text)

    override fun openUrl(url: String, bounds: Rect?) =
        leaveFor(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE), bounds)

    override fun webSearch(query: String, bounds: Rect?) = openUrl(assistant.settings.engine.searchUrl(query), bounds)
    override fun requestContactsPermission() = overlay.requestContactsPermission()
    override fun requestLocationPermission() = overlay.requestLocationPermission()
    override fun openSettings() {
        left()
        overlay.openSettings()
    }

    /** Runs [command]; first asks for what it needs (once: after that the command says what's missing itself). */
    fun run(command: Command, contact: Contact?, bounds: Rect?, askFirst: Boolean = true) {
        if (askFirst) {
            val missing = assistant.permissions.missing(command)
            if (missing.isNotEmpty()) {
                overlay.cancelRecognizer()
                overlay.askFor(missing) { run(command, contact, bounds, askFirst = false) }
                return
            }
        }
        overlay.cancelRecognizer()
        // "pause" and "play ..." decide what plays; anything else gets the music back first.
        if (command is Command.PlayMusic || command == Command.Media(MediaAction.PAUSE)) assistant.forgetMusic() else assistant.resumeMusic()
        if (command.usesMediaSession(assistant.skills) && !assistant.hasMediaAccess()) {
            // One-time setup: Android's notification-access screen is what grants media control.
            say(assistant.string(R.string.error_media_access))
            overlay.start(assistant.mediaAccessIntent(), bounds)
            return
        }
        if (command is Command.Routine) {
            runRoutine(command)
            return
        }
        if (command.isInformation(assistant.skills)) {
            // Answers stay on screen; Enter or a tap reads them out (once they've loaded).
            overlay.haptic()
            val reply = assistant.replies.fromLoaded(command, latest)
            if (reply != null) say(reply) else pendingAnswer = command
            return
        }
        // What waits (a lookup, a remote step) waits with the overlay: closing it drops the request.
        assistant.executor.execute(command, contact, surface(bounds), within = scope)
    }

    /**
     * Runs a routine's steps in turn. The overlay stays open while it talks (so Android keeps the app
     * running), and closes at the end unless a step opened an app over it.
     */
    private fun runRoutine(command: Command.Routine) {
        val routine = assistant.routine(command.name) ?: return
        overlay.haptic()
        overlay.toastText(assistant.string(R.string.routine_running, routine.name))
        // A routine that plays music decides about the music itself; otherwise it comes back at the end.
        val playsMusic = routine.steps.any { step -> assistant.parse(step).let { it is Command.PlayMusic || it is Command.Media } }
        if (playsMusic) assistant.forgetMusic()
        // Apps open over the overlay while it's open; once it has closed, from the background.
        assistant.runRoutine(routine, speaks, overlay = { if (overlay.gone) null else surface(null) }) { openedApp, finished ->
            if (!playsMusic) assistant.resumeMusic()
            if (finished && !openedApp && !overlay.closing) overlay.close()
        }
    }

    /**
     * Offers a spoken request this assistant didn't understand to the installed integrations that
     * take such requests (the user's Home Assistant, when set up); [otherwise] runs when none does,
     * or none understands it either.
     */
    private fun offerToIntegrations(text: String, otherwise: () -> Unit) {
        if (!assistant.takesUnknown) {
            otherwise()
            return
        }
        scope.launch {
            when (val step = assistant.tryIntegrations(text)) {
                is Step.Done, is Step.Failed, is Step.Ask -> assistant.executor.finish(step, surface(null))
                else -> otherwise()
            }
        }
    }

    /** The overlay as the place a command's outcome shows: apps open from [bounds], and a confirmation closes it. */
    private fun surface(bounds: Rect?): Surface = object : Surface {
        override fun start(intents: List<Intent>) = overlay.startFirst(intents, bounds)
        override fun say(text: String?, then: (() -> Unit)?) = this@VoiceSession.say(text, then)
        override fun show(text: String) = overlay.toastText(text)
        override fun ask(question: Step.Ask) = this@VoiceSession.ask(question)
        override fun done() = overlay.close()
        override fun acknowledge() = overlay.haptic()
    }

    // endregion

    // region Questions

    /** Asks [step]'s question, then listens for the answer. */
    private fun ask(step: Step.Ask) {
        overlay.toastText(step.question)
        question.value = AskedQuestion(step, now())
        say(step.question) { if (question.value?.step === step && !closed && !overlay.closing) startListening() }
    }

    /** What was heard after a question: its answer, or (when it isn't one) a new request. */
    private fun answer(asked: Step.Ask, text: String) {
        voiceQuery = text
        scope.launch {
            val step = asked.answer(text)
            if (step == null) {
                heard(text)
            } else {
                assistant.resumeMusic()
                assistant.executor.finish(step, surface(null))
            }
        }
    }

    // endregion

    // region Listening

    override fun toggleListening() {
        if (overlay.listening) overlay.stopRecognizer() else startListening(userAsked = true)
    }

    /** Opens ready for both: listens when the wake word opened it, or when "listen when opened" is on and nothing was prefilled. */
    fun listenOnOpen(woke: Boolean) {
        val settings = assistant.settings
        if (!woke && (!settings.listenOnOpen || overlay.text.isNotEmpty())) return
        if (!overlay.canListen) return
        if (overlay.hasMicrophone()) {
            startListening()
        } else if (!assistant.askedForMicrophone) {
            assistant.askedForMicrophone = true
            overlay.askForMicrophone()
        }
    }

    fun startListening(userAsked: Boolean = false) {
        if (!overlay.canListen) {
            if (userAsked) overlay.toast(R.string.error_no_recognizer)
            return
        }
        if (!overlay.hasMicrophone()) {
            if (userAsked) overlay.askForMicrophone()
            return
        }
        assistant.hush()
        assistant.pauseMusic()
        voiceText = overlay.text
        overlay.startRecognizer()
    }

    /** Typing while it listens means the user chose the keyboard: stop listening. */
    fun onTyped(text: String) {
        if (overlay.listening && text != voiceText) {
            overlay.cancelRecognizer()
            assistant.resumeMusic()
        }
    }

    /** Live transcript in the search bar, so results update as the user speaks. */
    fun onPartial(partial: String) {
        val text = withoutWakePhrase(partial)
        voiceText = text
        overlay.showHeard(text)
    }

    fun onSpoken(spoken: String) {
        val text = withoutWakePhrase(spoken).trim()
        if (text.isEmpty()) {
            assistant.resumeMusic()
            return
        }
        val asked = question.value
        question.value = null
        if (asked != null && now() - asked.at < QUESTION_TIMEOUT_MS) {
            voiceText = text
            overlay.showHeard(text)
            answer(asked.step, text)
            return
        }
        heard(text)
    }

    /** Runs a spoken request. */
    private fun heard(text: String) {
        voiceText = text
        overlay.showHeard(text)
        pendingSpoken = text
        voiceQuery = text
        pendingSpokenAt = now()
        // The live transcript usually already put this exact text in the bar, so the results for it
        // may be on screen and no new state will arrive: act on them now. If they're still being
        // worked out, the next state update runs the command instead.
        runPendingSpoken(latest, assistant.settings.runSpokenCommands)
    }

    fun onNothingHeard(code: Int) {
        assistant.resumeMusic()
        when (code) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> overlay.toast(R.string.error_mic_permission)
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                overlay.toast(R.string.error_voice_network)
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                overlay.toast(R.string.error_voice_language)
            // Silence or no match: just stop; the keyboard is still there.
            else -> Unit
        }
    }

    /** "ok Pocket, set a timer" -> "set a timer". */
    private fun withoutWakePhrase(text: String): String {
        val phrase = WakePhrase.words(assistant.settings.wakePhrase)
        val words = text.trim().split(Regex("\\s+"))
        if (phrase.isEmpty() || words.size <= phrase.size) return text
        val head = words.take(phrase.size).joinToString(" ")
        return if (WakePhrase.find(head, phrase) != null) words.drop(phrase.size).joinToString(" ") else text
    }

    // endregion

    private companion object {
        const val SPOKEN_TIMEOUT_MS = 4_000L

        /** How long a question ("Which one?") waits for its answer. */
        const val QUESTION_TIMEOUT_MS = 30_000L
    }
}

/**
 * The app's side of an overlay's conversation, from what [FastSearchApp] holds and the overlay's
 * [music]; [granted] says whether the overlay has been given a permission.
 */
class AppAssistant(
    private val app: FastSearchApp,
    private val music: MusicPause,
    granted: (String) -> Boolean,
) : VoiceSession.Assistant {
    override val permissions = CommandPermissions(
        granted,
        routineSteps = { name -> app.routines.find(name)?.steps.orEmpty().mapNotNull(app.parse) },
        sdk = Build.VERSION.SDK_INT,
        needs = { app.skills.needs(it) },
    )
    override val settings: AppSettings get() = app.preferences.settings.value
    override var askedForMicrophone: Boolean
        get() = app.preferences.askedForMicrophone
        set(value) {
            app.preferences.askedForMicrophone = value
        }
    override val executor get() = app.executor
    override val replies get() = app.infoReplies
    override val skills get() = app.skills
    override fun parse(text: String) = app.parse(text)
    override fun speak(text: String, then: (() -> Unit)?) = app.speaker.speak(text, then)
    override fun hush() {
        app.routineRunner.cancel()
        app.speaker.stop()
    }
    override fun quiet() {
        app.routineRunner.silence()
        app.speaker.stop()
    }
    override fun pauseMusic() = music.pause()
    override fun resumeMusic() = music.resume()
    override fun forgetMusic() = music.forget()
    override fun hasMediaAccess() = app.media.hasAccess()
    override fun mediaAccessIntent(): Intent = app.media.accessIntent()
    override fun uninstallIntent(entry: AppEntry): Intent = app.apps.uninstallIntent(entry)
    override fun routine(name: String) = app.routines.find(name)
    override fun runRoutine(routine: Routine, speak: Boolean, overlay: () -> Surface?, done: (Boolean, Boolean) -> Unit) =
        app.routineRunner.start(routine, speak, overlay, done)
    override val appsLoaded get() = app.apps.apps.value.isNotEmpty()
    override val takesUnknown get() = app.commands.takesUnknown
    override suspend fun tryIntegrations(text: String) = app.commands.tryIntegrations(text)
    override fun string(id: Int, vararg args: Any): String = app.localized.getString(id, *args)
    override fun forApp(label: String) = app.responder.forApp(label)
    override fun forNoApp(name: String) = app.responder.forNoApp(name)
    override fun forNothing(query: String) = app.responder.forNothing(query)
    override fun forCalculation(result: Calculator.Result) = app.responder.forCalculation(result)
}
