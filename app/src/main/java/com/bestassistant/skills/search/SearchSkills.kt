package com.bestassistant.skills.search

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.MusicApp
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Skill
import com.bestassistant.skills.Texts
import com.bestassistant.skills.skillOf
import com.fastsearch.R
import com.fastsearch.data.AppSettings

/**
 * Looking things up elsewhere: the web with the search engine from settings, YouTube's own search,
 * and opening an app by name (which runs as the top app result, so it has nothing to plan).
 */
class SearchSkills(private val texts: Texts, private val settings: () -> AppSettings) {

    val youTube = skillOf<Command.YouTubeSearch>(
        "youtube_search",
        matchers = listOf(CommandParser.matcher("youTube")),
        reply = { c, _ -> texts.get(R.string.say_youtube, c.query) },
    ) { c, _ ->
        // YouTube's own search, or its results page (which the app opens too).
        Step.Launch(
            listOf(
                Intent(Intent.ACTION_SEARCH).setPackage(MusicApp.YOUTUBE.packageName).putExtra(SearchManager.QUERY, c.query),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(c.query))),
            ),
        )
    }

    val webSearch = skillOf<Command.WebSearch>(
        "web_search",
        matchers = listOf(CommandParser.matcher("webSearch")),
        reply = { c, _ -> texts.get(R.string.say_search, c.query) },
    ) { c, _ ->
        Step.Launch(listOf(Intent(Intent.ACTION_VIEW, Uri.parse(settings().engine.searchUrl(c.query))).addCategory(Intent.CATEGORY_BROWSABLE)))
    }

    val openApp = skillOf<Command.OpenApp>(
        "open_app",
        kind = Kind.OPEN_APP,
        matchers = listOf(CommandParser.matcher("openApp")),
        reply = { c, _ -> texts.get(R.string.say_open_app, c.name) },
    ) { _, _ -> Step.Done(null) }

    /** In the order their matchers are asked: YouTube first, opening an app last of all. */
    val all: List<Skill<*>> = listOf(youTube, webSearch, openApp)
}
