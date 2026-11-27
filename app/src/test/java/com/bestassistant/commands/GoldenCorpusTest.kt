package com.bestassistant.commands

import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.integrations.jellyfin.JellyfinIntegration
import com.bestassistant.integrations.jellyfin.JellyfinRequests
import com.bestassistant.integrations.jellyfin.Library
import com.bestassistant.integrations.tasker.TaskRequests
import com.bestassistant.integrations.tasker.TaskerIntegration
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/**
 * What every known phrase does today, so moving the matchers around can't change a sentence's
 * meaning by accident.
 *
 * `golden/commands.tsv` holds one phrase per line, a tab, and what [CommandParser] makes of it: the
 * command's `toString()`, or `SEARCH` when it stays an ordinary search. `#` lines are comments.
 * A deliberate change isn't typed in by hand: run the tests with `-Pgolden.update` and the file is
 * rewritten from the parser as it is now, for reviewers to read as a diff. A new phrase can be added
 * on a line of its own, without a tab, and the same run fills in what it does.
 */
class GoldenCorpusTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning, as in the other parser tests. */
    private val now = LocalDateTime.of(2026, 10, 17, 8, 15)

    /**
     * Every integration that understands requests, in the app's order (`FastSearchApp`), with a
     * library that holds one movie, and one routine: what the phrases are heard against.
     */
    @Before
    fun install() {
        val library = Library().apply { set(listOf("Inception")) }
        CommandParser.integrations = listOf(
            CommandParser.Installed(TaskerIntegration.ID, TaskRequests),
            CommandParser.Installed(JellyfinIntegration.ID, JellyfinRequests({ true }, library)),
            CommandParser.Installed(HomeAssistantIntegration.ID, HomeRequests),
        )
        CommandParser.routines = listOf(CommandParser.RoutineTrigger("Good morning", setOf("good morning", "morning routine")))
    }

    @After
    fun uninstall() {
        CommandParser.integrations = emptyList()
        CommandParser.routines = emptyList()
    }

    @Test
    fun goldenCorpus() {
        val lines = javaClass.getResource(RESOURCE)!!.readText(Charsets.UTF_8).lines().dropLastWhile { it.isEmpty() }
        if (System.getProperty("golden.update") == "true") return rewrite(lines)

        val phrases = lines.filter(::isPhrase)
        val changed = phrases.mapNotNull { line ->
            val phrase = line.substringBefore('\t')
            val expected = if ('\t' in line) line.substringAfter('\t') else "nothing (a new phrase: run with -Pgolden.update)"
            val got = understood(phrase)
            if (got == expected) null else "$phrase: expected $expected, got $got"
        }
        val twice = phrases.groupingBy { it.substringBefore('\t') }.eachCount().filterValues { it > 1 }.keys.map { "$it: listed twice" }
        val problems = changed + twice
        assertTrue(
            "${problems.size} of ${phrases.size} phrases in $RESOURCE (run with -Pgolden.update if it's meant):\n" +
                problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    /** What the parser makes of [phrase], as the corpus writes it. */
    private fun understood(phrase: String): String = CommandParser.parse(phrase, now)?.toString() ?: SEARCH

    /** Comments and blank lines as they are; every phrase with what it does now. */
    private fun rewrite(lines: List<String>) {
        val source = File(SOURCE)
        check(source.isFile) { "${source.absolutePath} not found: the tests run from the app module" }
        val updated = lines.map { line ->
            if (!isPhrase(line)) line else line.substringBefore('\t').let { "$it\t${understood(it)}" }
        }
        source.writeText(updated.joinToString("\n", postfix = "\n"), Charsets.UTF_8)
    }

    /** Everything but blank lines and comments; a line that starts with the tab is the empty request. */
    private fun isPhrase(line: String) = line.isNotEmpty() && !line.startsWith("#")

    private companion object {
        const val RESOURCE = "/golden/commands.tsv"
        const val SOURCE = "src/test/resources/golden/commands.tsv"
        const val SEARCH = "SEARCH"
    }
}
