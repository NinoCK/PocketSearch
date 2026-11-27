package com.bestassistant.commands

import com.bestassistant.commands.match.RoutineTrigger
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.integrations.jellyfin.JellyfinIntegration
import com.bestassistant.integrations.jellyfin.JellyfinRequests
import com.bestassistant.integrations.jellyfin.Library
import com.bestassistant.integrations.tasker.TaskRequests
import com.bestassistant.integrations.tasker.TaskerIntegration
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/**
 * What every phrase in `characterisation/router.tsv` meant before requests were routed through
 * matchers, checked against what it means now. Temporary: the golden corpus takes over once it's
 * merged. Each run writes what the parser said to `build/characterisation/router.tsv`, which is
 * copied over the expected file only when a change of meaning is intended.
 */
class RouterCharacterisationTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning, as in the parser tests. */
    private val now = LocalDateTime.of(2026, 10, 17, 8, 15)

    /** Tasker, Jellyfin (knowing one movie) and Home Assistant, in the app's order, and one routine. */
    private val router = CommandRouter(
        MatcherOrder.installed(
            listOf(
                TaskerIntegration.ID to TaskRequests,
                JellyfinIntegration.ID to JellyfinRequests({ true }, Library().apply { set(listOf("Inception")) }),
                HomeAssistantIntegration.ID to HomeRequests,
            ),
            listOf(RoutineTrigger("Good morning", setOf("good morning", "morning routine"))),
        ),
    )

    private fun meaning(phrase: String): String = router.parse(phrase, now)?.toString() ?: "SEARCH"

    @Test
    fun everyPhraseMeansWhatItDid() {
        val lines = javaClass.getResourceAsStream("/characterisation/router.tsv")!!.bufferedReader().readLines()
        val failures = mutableListOf<String>()
        val results = lines.map { line ->
            if (line.isBlank() || line.startsWith("#")) return@map line
            val (phrase, expected) = line.split('\t', limit = 2)
            val actual = meaning(phrase)
            if (actual != expected) failures += "$phrase: expected $expected, got $actual"
            "$phrase\t$actual"
        }
        File("build/characterisation").mkdirs()
        File("build/characterisation/router.tsv").writeText(results.joinToString("\n", postfix = "\n"))
        val unstable = results.filter { Regex("@[0-9a-f]{5,}").containsMatchIn(it) }
        assertTrue("results that differ from run to run:\n${unstable.joinToString("\n")}", unstable.isEmpty())
        assertTrue("${failures.size} phrases changed meaning:\n${failures.joinToString("\n")}", failures.isEmpty())
    }
}
