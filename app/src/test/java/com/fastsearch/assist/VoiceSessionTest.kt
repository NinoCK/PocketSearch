package com.fastsearch.assist

import android.content.Intent
import androidx.compose.ui.geometry.Rect
import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.bestassistant.routines.Routine
import com.bestassistant.run.CommandExecutor
import com.bestassistant.run.CommandPermissions
import com.bestassistant.run.InfoReplies
import com.bestassistant.run.Surface
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.SkillRegistry
import com.bestassistant.skills.builtInSkills
import com.fastsearch.data.AppEntry
import com.fastsearch.data.AppSettings
import com.fastsearch.search.Calculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSessionTest {

    /** An overlay that records what it was asked to do. */
    private class FakeOverlay : VoiceSession.Overlay {
        override var text = ""
        val toasts = mutableListOf<String>()
        var recognizerStarts = 0

        override fun showHeard(text: String) {
            this.text = text
        }

        override val canListen = true
        override var listening = false
        override fun hasMicrophone() = true
        override fun askForMicrophone() = Unit
        override fun startRecognizer() {
            recognizerStarts++
            listening = true
        }

        override fun stopRecognizer() {
            listening = false
        }

        override fun cancelRecognizer() {
            listening = false
        }

        override fun askFor(permissions: List<String>, then: () -> Unit) = then()
        override fun startFirst(intents: List<Intent>, bounds: Rect?) = true
        override fun start(intent: Intent, bounds: Rect?) = Unit
        override fun haptic() = Unit
        override fun toast(message: Int) = Unit
        override fun toastText(message: String) {
            toasts += message
        }

        override fun close() = Unit
        override val closing = false
        override val gone = false

        override fun openApp(entry: AppEntry, bounds: Rect?) = Unit
        override fun openAppInfo(entry: AppEntry, bounds: Rect?) = Unit
        override fun openSettings() = Unit
        override fun copyText(text: String) = Unit
        override fun requestContactsPermission() = Unit
        override fun requestLocationPermission() = Unit
    }

    /** The app's side: commands are planned from [steps] (done, otherwise) and recorded; speech finishes when the test says. */
    private class FakeAssistant(scope: CoroutineScope) : VoiceSession.Assistant {
        val steps = mutableMapOf<Command, Step>()
        val planned = mutableListOf<Command>()
        val spoken = mutableListOf<String>()
        val speaking = mutableListOf<() -> Unit>()
        var musicResumed = 0

        override val settings = AppSettings(wakePhrase = "ok pocket")
        override var askedForMicrophone = false
        override val executor = CommandExecutor(
            plan = { command, _ -> planned += command; steps[command] ?: Step.Done(null) },
            reply = { _, _ -> null },
            scope = scope,
        )
        override val replies: InfoReplies get() = error("no information requests here")
        override val skills = SkillRegistry(builtInSkills(FakeHost()))
        override val permissions = CommandPermissions(granted = { true }, routineSteps = { emptyList() }, sdk = 34, needs = skills::needs)
        override fun parse(text: String): Command? = null
        override fun speak(text: String, then: (() -> Unit)?) {
            spoken += text
            then?.let(speaking::add)
        }

        override fun hush() = Unit
        var quieted = 0
        override fun quiet() {
            quieted++
        }
        override fun pauseMusic() = Unit
        override fun resumeMusic() {
            musicResumed++
        }

        override fun forgetMusic() = Unit
        override fun hasMediaAccess() = true
        override fun mediaAccessIntent() = Intent()
        override fun uninstallIntent(entry: AppEntry) = Intent()
        override fun routine(name: String): Routine? = null
        override fun runRoutine(routine: Routine, speak: Boolean, overlay: () -> Surface?, done: (Boolean, Boolean) -> Unit) = Unit
        override val appsLoaded = true
        override val takesUnknown = false
        override suspend fun tryIntegrations(text: String): Step? = null
        override fun string(id: Int, vararg args: Any) = "string $id"
        override fun forApp(label: String) = "Opening $label."
        override fun forNoApp(name: String) = "There's no app called $name."
        override fun forNothing(query: String) = "I can't do $query yet."
        override fun forCalculation(result: Calculator.Result) = "That's ${result.formatted}."
    }

    private var clock = 1_000_000L

    private fun CoroutineScope.session(
        overlay: FakeOverlay,
        assistant: FakeAssistant,
        question: MutableStateFlow<AskedQuestion?> = MutableStateFlow(null),
    ) = VoiceSession(overlay, assistant, question, scope = this, now = { clock })

    @Test
    fun wakePhraseIsStripped() = runBlocking {
        val overlay = FakeOverlay()
        val session = session(overlay, FakeAssistant(this))
        session.onPartial("ok pocket set a")
        assertEquals("set a", overlay.text)
        session.onSpoken("ok pocket set a timer for 5 minutes")
        assertEquals("set a timer for 5 minutes", overlay.text)
        // Only at the start, and never all of it.
        session.onSpoken("tell ok pocket a joke")
        assertEquals("tell ok pocket a joke", overlay.text)
        session.onSpoken("ok pocket")
        assertEquals("ok pocket", overlay.text)
    }

    @Test
    fun spokenRunsOnceItsResultsArrive() = runBlocking {
        val assistant = FakeAssistant(this)
        val session = session(FakeOverlay(), assistant)
        session.onSpoken("show my alarms")
        assertTrue(assistant.planned.isEmpty()) // its results aren't on screen yet
        clock += 3_000
        session.onState(SearchUiState(query = "show my alarms", command = Command.ShowAlarms, topHit = TopHit.Run(Command.ShowAlarms)))
        assertEquals(listOf<Command>(Command.ShowAlarms), assistant.planned)
    }

    @Test
    fun spokenTimesOut() = runBlocking {
        val assistant = FakeAssistant(this)
        val session = session(FakeOverlay(), assistant)
        session.onSpoken("show my alarms")
        clock += 4_001
        session.onState(SearchUiState(query = "show my alarms", command = Command.ShowAlarms, topHit = TopHit.Run(Command.ShowAlarms)))
        assertTrue(assistant.planned.isEmpty())
        // Given up on: the music that was paused for listening comes back.
        assertEquals(1, assistant.musicResumed)
    }

    @Test
    fun questionSurvivesRecreation() = runBlocking {
        val held = MutableStateFlow<AskedQuestion?>(null) // what the view model keeps
        val assistant = FakeAssistant(this)
        val remind = Command.Remind("call mom", null)
        var answered: String? = null
        assistant.steps[remind] = Step.Ask("When should I remind you?") { answer ->
            answered = answer
            Step.Done("Reminder set for 5 PM")
        }

        val before = FakeOverlay()
        val first = session(before, assistant, held)
        first.run(remind, null, null)
        assertEquals(listOf("When should I remind you?"), assistant.spoken)

        // The phone is turned while the question is still being said: this overlay is gone.
        first.close()
        assistant.speaking.forEach { it() }
        assertEquals(0, before.recognizerStarts)

        val after = FakeOverlay()
        val second = session(after, assistant, held)
        second.onSpoken("at 5 pm")
        yield()
        assertEquals("at 5 pm", answered)
        assertEquals(listOf("Reminder set for 5 PM"), after.toasts)
        assertNull(held.value)
        // Answered, not run as a request of its own: the results for "at 5 pm" don't run anything.
        second.onState(SearchUiState(query = "at 5 pm", command = Command.ShowAlarms, topHit = TopHit.Run(Command.ShowAlarms)))
        assertEquals(listOf<Command>(remind), assistant.planned)
    }

    @Test
    fun questionListensForItsAnswer() = runBlocking {
        val assistant = FakeAssistant(this)
        val remind = Command.Remind("call mom", null)
        assistant.steps[remind] = Step.Ask("When should I remind you?") { null }
        val overlay = FakeOverlay()
        session(overlay, assistant).run(remind, null, null)
        assistant.speaking.forEach { it() }
        assertEquals(1, overlay.recognizerStarts)
    }

    @Test
    fun leavingStopsTalkingAndListening() = runBlocking {
        val assistant = FakeAssistant(this)
        val remind = Command.Remind("call mom", null)
        assistant.steps[remind] = Step.Ask("When should I remind you?") { null }
        val overlay = FakeOverlay()
        val session = session(overlay, assistant)
        session.run(remind, null, null)
        session.left()
        assertEquals(1, assistant.quieted)
        // The question it was asking isn't waited for either.
        assistant.speaking.forEach { it() }
        assertEquals(0, overlay.recognizerStarts)
    }

    @Test
    fun oldQuestionIsNotAnswered() = runBlocking {
        val held = MutableStateFlow<AskedQuestion?>(null)
        val assistant = FakeAssistant(this)
        var answered = false
        held.value = AskedQuestion(Step.Ask("Which one?") { answered = true; null }, at = clock)
        clock += 30_001
        val overlay = FakeOverlay()
        session(overlay, assistant, held).onSpoken("show my alarms")
        yield()
        assertEquals(false, answered)
        assertNull(held.value)
        assertEquals("show my alarms", overlay.text)
    }
}
