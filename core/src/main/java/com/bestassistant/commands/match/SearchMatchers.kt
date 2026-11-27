package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.DeviceMatchers.panel
import com.bestassistant.commands.route.Matcher

/** Searching YouTube or the web, and opening apps: what's asked for by name rather than understood. */
object SearchMatchers {

    val youTube: Matcher = Matcher("youTube") { youTube(it.text) }
    val webSearch: Matcher = Matcher("webSearch") { webSearch(it.text) }
    val openApp: Matcher = Matcher("openApp") { openApp(it.text) }

    private val youTubeName = "(?:youtube|you tube)"
    private val youTubeLead = Regex("^(?:search|look up|look for|find)(?: on| in)? $youTubeName(?: for)?(?: (.+))?$")
    private val youTubeFirst = Regex("^$youTubeName (?:search|search for|look up|find)(?: for)? (.+)$")
    private val onYouTube = Regex(
        "^(?:search for|search|look up|look for|find|show me|watch|i want to watch|let me watch|open|find me)(?: me)? (.+?) (?:on|in) $youTubeName$",
    )
    private val youTubeVideos = Regex("^(?:show me |find |search for |find me )?(?:a |some )?youtube videos? (?:of|about|on|for|with) (.+)$")

    private fun youTube(text: String): Command? {
        youTubeLead.matchEntire(text)?.let { m ->
            val query = m.groupValues[1].trim()
            // "search youtube music for ..." is the music app.
            if (query.startsWith("music")) return null
            return if (query.isEmpty()) Command.OpenApp("YouTube") else Command.YouTubeSearch(query)
        }
        val query = youTubeFirst.matchEntire(text)?.groupValues?.get(1)
            ?: onYouTube.matchEntire(text)?.groupValues?.get(1)
            ?: youTubeVideos.matchEntire(text)?.groupValues?.get(1)
            ?: return null
        return query.trim().takeIf { it.isNotEmpty() }?.let(Command::YouTubeSearch)
    }

    // Longest first: "search the web for x" isn't a search for "the web for x".
    private val searchLeads = listOf(
        "search on the internet for", "search the internet for", "search duckduckgo for", "search on google for",
        "search the web for", "google search for", "search online for", "search google for", "search bing for",
        "look online for", "web search for", "search the web", "look up online", "google search", "search online",
        "find online", "web search", "search for", "search", "google",
    )
    private val searchPattern = Regex("^(?:${searchLeads.joinToString("|")})(?: for)? (.+)$")
    private val searchOnWeb = Regex("^(.+?) (?:on the web|on the internet|online|on google)$")
    private val findOnWeb = Regex("^(?:search for|look up|look for|search|find|google) (.+?) (?:on the web|on the internet|online|on google)$")

    /** "google maps", "google photos": the user is looking for the app, not searching Google. */
    private val googleApps = setOf(
        "maps", "photos", "drive", "play", "play store", "chrome", "calendar", "keep", "translate", "lens", "news", "home",
        "assistant", "pay", "wallet", "fit", "meet", "docs", "sheets", "slides", "earth", "tv", "files", "messages",
        "contacts", "phone", "clock", "calculator", "camera", "gemini", "one", "authenticator", "podcasts", "music",
        "app", "settings", "account", "voice", "duo", "chat", "gmail",
    )

    private fun webSearch(text: String): Command? {
        // "look up pizza places online"
        findOnWeb.matchEntire(text)?.let { return Command.WebSearch(it.groupValues[1].trim()) }
        val m = searchPattern.matchEntire(text) ?: return null
        val query = m.groupValues[1].trim()
        // "search wikipedia for ..." is the Wikipedia lookup's.
        if (query.startsWith("wikipedia") || query.startsWith("wiki ")) return null
        if (text.startsWith("google ") && !text.startsWith("google search") && query in googleApps) return null
        // "search for x on the web" says the same thing twice.
        val cleaned = searchOnWeb.matchEntire(query)?.groupValues?.get(1)?.trim() ?: query
        return cleaned.takeIf { it.isNotEmpty() }?.let(Command::WebSearch)
    }

    private val openPattern = Regex("^(?:open|launch|start|run|go to|show me) (?:up )?(?:the |my )?(.+?)(?: app| application)?$")

    private fun openApp(text: String): Command? {
        val name = openPattern.matchEntire(text)?.groupValues?.get(1)?.trim() ?: return null
        if (name.isEmpty()) return null
        panel(name)?.let { return it }
        return Command.OpenApp(name)
    }
}
