package com.fastsearch.assist

import com.bestassistant.commands.Command
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** The search screen parses each query once, and never pairs a query with an older query's command. */
class ParsedQueryTest {

    /** A stand-in parser whose command names the query it came from. */
    private fun commandFor(query: String): Command = Command.Lookup(query)

    @Test
    fun parsesEachQueryOnce() = runBlocking {
        val calls = AtomicInteger()
        val queries = flowOf("weather", "weather", "timer 5 min", "call mom")

        val parsed = parsedQueries(queries) { calls.incrementAndGet(); commandFor(it) }.toList()

        assertEquals(3, calls.get())
        assertEquals(listOf("weather", "timer 5 min", "call mom"), parsed.map { it.query })
    }

    @Test
    fun latestQueryWins() = runBlocking {
        val older = "weather in lon"
        val newer = "weather in london"
        val queries = MutableStateFlow(older)
        val olderStarted = CountDownLatch(1)
        val olderDone = CountDownLatch(1)
        val parse = { query: String ->
            if (query == older) {
                olderStarted.countDown()
                Thread.sleep(300) // still parsing when the next keystroke arrives
                olderDone.countDown()
            }
            commandFor(query)
        }
        val emitted = Collections.synchronizedList(mutableListOf<ParsedQuery>())

        val collecting = launch(Dispatchers.Default) { parsedQueries(queries, parse).collect { emitted += it } }
        assertTrue(olderStarted.await(5, TimeUnit.SECONDS))
        queries.value = newer
        assertTrue(olderDone.await(5, TimeUnit.SECONDS))
        withTimeout(5_000) { while (emitted.lastOrNull()?.query != newer) delay(10) }
        delay(100) // nothing from the older query may land after the newer one
        collecting.cancel()

        assertEquals(newer, emitted.last().query)
        assertTrue("$emitted", emitted.all { it.command == commandFor(it.query) })
    }
}
