package com.bestassistant.run

import android.content.Intent
import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandExecutorTest {

    /** A surface that records what it was asked to do; [opens] says whether an app takes the intents. */
    private class FakeSurface(private val opens: Boolean = true) : Surface {
        val started = mutableListOf<List<Intent>>()
        val said = mutableListOf<String?>()
        val shown = mutableListOf<String>()
        val asked = mutableListOf<Step.Ask>()
        var done = 0
        var acknowledged = 0

        /** When set, replies report back only once this is called (as speech does, later). */
        var holdReplies = false
        val waiting = mutableListOf<() -> Unit>()

        override fun start(intents: List<Intent>): Boolean {
            started += intents
            return opens
        }

        override fun say(text: String?, then: (() -> Unit)?) {
            said += text
            if (then == null) return
            if (holdReplies) waiting += then else then()
        }

        override fun show(text: String) {
            shown += text
        }

        override fun ask(question: Step.Ask) {
            asked += question
        }

        override fun done() {
            done++
        }

        override fun acknowledge() {
            acknowledged++
        }
    }

    private val command = Command.ShowAlarms
    private val plain = Intent()
    private val found = Intent()

    private fun CoroutineScope.executor(step: Step, lookupTimeoutMs: Long = 3_000) = CommandExecutor(
        plan = { _, _ -> step },
        reply = { _, _ -> "Here are your alarms." },
        scope = this,
        lookupTimeoutMs = lookupTimeoutMs,
        noApp = { "There's no app for that." },
    )

    @Test
    fun launchTriesLookupFirst() = runBlocking {
        val surface = FakeSurface()
        executor(Step.Launch(listOf(plain), lookup = { listOf(found) })).execute(command, null, surface, within = this)
        yield()
        assertEquals(1, surface.started.size)
        assertSame(found, surface.started[0][0])
        assertSame(plain, surface.started[0][1])
        assertEquals(listOf<String?>("Here are your alarms."), surface.said)
        assertEquals(1, surface.acknowledged)
    }

    @Test
    fun lookupTimeoutFallsBack() = runBlocking {
        val surface = FakeSurface()
        val slow = Step.Launch(listOf(plain), lookup = { delay(10_000); listOf(found) })
        executor(slow, lookupTimeoutMs = 50).execute(command, null, surface, within = this)
        delay(500)
        assertEquals(1, surface.started.size)
        assertEquals(1, surface.started[0].size)
        assertSame(plain, surface.started[0][0])
    }

    @Test
    fun launchWithoutLookupStartsAtOnce() = runBlocking {
        val surface = FakeSurface()
        // The overlay's tap: nothing to wait for, so the app opens before execute returns.
        executor(Step.Launch(listOf(plain))).execute(command, null, surface, within = this)
        assertEquals(1, surface.started.size)
    }

    @Test
    fun doneSaysSpokenOverReply() = runBlocking {
        val surface = FakeSurface()
        executor(Step.Done("Alarm off", spoken = "Your 7 o'clock alarm is off.")).execute(command, null, surface, within = this)
        assertEquals(listOf<String?>("Your 7 o'clock alarm is off."), surface.said)
        assertEquals(listOf("Alarm off"), surface.shown)
        assertEquals(1, surface.done)
        assertEquals(1, surface.acknowledged)
    }

    @Test
    fun doneWithoutSpokenSaysReply() = runBlocking {
        val surface = FakeSurface()
        executor(Step.Done(null)).execute(command, null, surface, within = this)
        assertEquals(listOf<String?>("Here are your alarms."), surface.said)
        assertTrue(surface.shown.isEmpty())
        assertEquals(1, surface.done)
    }

    @Test
    fun failedShowsAndSaysWhy() = runBlocking {
        val surface = FakeSurface()
        executor(Step.Failed("No torch on this phone.")).execute(command, null, surface, within = this)
        assertEquals(listOf("No torch on this phone."), surface.shown)
        assertEquals(listOf<String?>("No torch on this phone."), surface.said)
        assertEquals(0, surface.done)
        assertEquals(0, surface.acknowledged)
    }

    @Test
    fun remoteThatLaunches() = runBlocking {
        val surface = FakeSurface()
        val remote = Step.Remote { Step.Launch(listOf(found), spoken = "Sending Alex where you are.") }
        val opened = executor(remote).executeAndWait(command, null, surface)
        assertTrue(opened)
        assertEquals(1, surface.started.size)
        assertSame(found, surface.started[0][0])
        assertEquals(listOf<String?>("Sending Alex where you are."), surface.said)
        // Once for the request; the app it opens afterwards is the same request.
        assertEquals(1, surface.acknowledged)
    }

    @Test
    fun remoteThatFinishes() = runBlocking {
        val surface = FakeSurface()
        val opened = executor(Step.Remote { Step.Done("Light on", spoken = "The kitchen light is on.") }).executeAndWait(command, null, surface)
        assertFalse(opened)
        assertEquals(listOf<String?>("The kitchen light is on."), surface.said)
        assertEquals(1, surface.done)
        // The remote step, then its confirmation: as before, twice.
        assertEquals(2, surface.acknowledged)
    }

    @Test
    fun askGoesToSurface() = runBlocking {
        val ask = Step.Ask("When should I remind you?") { null }
        val surface = FakeSurface()
        executor(ask).execute(command, null, surface, within = this)
        assertEquals(listOf(ask), surface.asked)
        assertTrue(surface.said.isEmpty())
        assertEquals(0, surface.done)
    }

    @Test
    fun noAppSaysErrorNoApp() = runBlocking {
        var followedUp = false
        val surface = FakeSurface(opens = false)
        val step = Step.Launch(listOf(plain), confirmation = "Timer set", then = { followedUp = true })
        val opened = executor(step).executeAndWait(command, null, surface)
        assertFalse(opened)
        assertEquals(listOf("There's no app for that."), surface.shown)
        assertEquals(listOf<String?>("There's no app for that."), surface.said)
        assertEquals(0, surface.done)
        yield()
        assertFalse(followedUp)
    }

    @Test
    fun confirmationShowsAndCloses() = runBlocking {
        var followedUp = false
        val surface = FakeSurface()
        val step = Step.Launch(listOf(plain), confirmation = "Timer set for 5 minutes", then = { followedUp = true })
        assertTrue(executor(step).executeAndWait(command, null, surface))
        assertEquals(listOf("Timer set for 5 minutes"), surface.shown)
        assertEquals(1, surface.done)
        yield()
        assertTrue(followedUp)
    }

    @Test
    fun executeAndWaitWaitsForTheReply() = runBlocking {
        val surface = FakeSurface().apply { holdReplies = true }
        val run = launch { executor(Step.Done(null)).executeAndWait(command, null, surface) }
        yield()
        assertTrue(run.isActive)
        surface.waiting.single().invoke()
        run.join()
        assertEquals(1, surface.done)
    }

    @Test
    fun finishLeavesLaunchesAlone() = runBlocking {
        // An answer that would open an app is dropped, as it always has been.
        val surface = FakeSurface()
        executor(Step.Done(null)).finish(Step.Launch(listOf(plain)), surface)
        assertTrue(surface.started.isEmpty())
        assertTrue(surface.said.isEmpty())
    }

    @Test
    fun finishConfirmsWithoutACommandReply() = runBlocking {
        val surface = FakeSurface()
        executor(Step.Done(null)).finish(Step.Done("Added"), surface)
        // No command, so no reply of its own: nothing to say beyond what the step says.
        assertEquals(listOf<String?>(null), surface.said)
        assertEquals(listOf("Added"), surface.shown)
        assertEquals(1, surface.done)
    }
}
