package com.fastsearch

import com.bestassistant.commands.Command
import com.bestassistant.integration.Integration
import com.bestassistant.integration.RequestParser
import com.bestassistant.integration.Setting
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.integrations.jellyfin.JellyfinIntegration
import com.bestassistant.integrations.jellyfin.JellyfinRequests
import com.bestassistant.integrations.jellyfin.Library
import com.bestassistant.routines.Routine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import kotlin.coroutines.CoroutineContext

/** The router the app starts with, and keeps, for what is installed. */
class RouterStartupTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning, as in the parser tests. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)

    /** An installed integration that only finds requests: no phone, no settings. */
    private class Installed(override val id: String, override val parser: RequestParser) : Integration {
        override val name = id
        override val description = ""
        override val icon = 0
        override val summary: Flow<String> = emptyFlow()
        override fun settings(): List<Setting> = emptyList()
    }

    private val homeAssistant = Installed(HomeAssistantIntegration.ID, HomeRequests)
    private val goodMorning = Routine("good-morning", listOf("Good morning"), listOf("weather today"))

    /** Never runs what it's given: whatever the router knows then, it knew from the start. */
    private val stalled = CoroutineScope(
        object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
        },
    )

    private fun integrationOf(command: Command?) = (command as? Command.Integration)?.integration

    @Test
    fun installedIntegrationsAtStartup() {
        val router = installedRouters(MutableStateFlow(listOf(homeAssistant)), MutableStateFlow(listOf(goodMorning)), stalled).value
        // The first request after the process starts, straight from the wake word: no web search.
        assertEquals(HomeAssistantIntegration.ID, integrationOf(router.parse("turn on the kitchen light", morning)))
        assertEquals(Command.Routine("Good morning"), router.parse("good morning", morning))
    }

    @Test
    fun followsWhatIsInstalled() {
        val installed = MutableStateFlow<List<Integration>>(listOf(homeAssistant))
        val routines = MutableStateFlow(emptyList<Routine>())
        val scope = CoroutineScope(Dispatchers.Default + Job())
        try {
            val routers = installedRouters(installed, routines, scope)
            // One change at a time, each waited for, so no router built in between can pass for the last one.
            routines.value = listOf(goodMorning)
            runBlocking { withTimeout(5_000) { routers.first { it.parse("good morning", morning) is Command.Routine } } }
            installed.value = emptyList()
            val router = runBlocking {
                withTimeout(5_000) { routers.first { it.parse("turn on the kitchen light", morning) !is Command.Integration } }
            }
            assertEquals(Command.Routine("Good morning"), router.parse("good morning", morning))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun integrationsAreAskedInTheirOwnOrder() {
        // Given Home Assistant first, Jellyfin is still asked before it: "pause the movie on the tv" is what's
        // playing, though Home Assistant would take it too.
        val jellyfin = Installed(JellyfinIntegration.ID, JellyfinRequests({ true }, Library()))
        val router = installedRouter(listOf(homeAssistant, jellyfin), emptyList())
        assertEquals(JellyfinIntegration.ID, integrationOf(router.parse("pause the movie on the tv", morning)))
        assertEquals(HomeAssistantIntegration.ID, integrationOf(installedRouter(listOf(homeAssistant), emptyList()).parse("pause the movie on the tv", morning)))
    }
}
