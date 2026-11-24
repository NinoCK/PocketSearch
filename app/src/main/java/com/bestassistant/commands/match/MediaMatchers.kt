package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.MediaAction
import com.bestassistant.commands.MusicApp
import com.bestassistant.commands.MusicKind
import com.bestassistant.commands.route.Matcher

/** What's playing: the media keys and player controls ("next song", "shuffle"), and music to play ("play iron maiden"). */
object MediaMatchers {

    val media: Matcher = Matcher("media") { media(it.text) }
    val music: Matcher = Matcher("music") { music(it.text) }

    private val nowPlaying = setOf(
        "what's playing", "what is playing", "whats playing", "what's this song", "what is this song", "what song is this",
        "what song is playing", "what's the song", "what song is that", "which song is this", "who sings this",
        "who sings this song", "who is singing", "who's singing", "what am i listening to", "name this song",
        "what's playing right now", "what's on", "song name", "what track is this", "what's this track",
    )
    private val likeSong = setOf(
        "like this song", "like this", "like the song", "like this track", "like it", "love this song", "heart this song",
        "save this song", "save this track", "save the song", "add this song to my liked songs", "add to liked songs",
        "add this to my liked songs", "add this song to liked songs", "add to my liked songs", "add this to liked songs",
    )
    private val shuffleOn = setOf(
        "shuffle", "shuffle on", "turn on shuffle", "turn shuffle on", "enable shuffle", "shuffle mode on", "start shuffling",
        "shuffle the songs", "shuffle songs", "shuffle my music", "shuffle the music",
    )
    private val shuffleOff = setOf(
        "shuffle off", "turn off shuffle", "turn shuffle off", "disable shuffle", "shuffle mode off", "stop shuffling",
        "stop shuffle", "no shuffle",
    )
    private val repeatOn = setOf(
        "repeat", "repeat on", "turn on repeat", "turn repeat on", "enable repeat", "repeat this song", "repeat the song",
        "repeat song", "loop this song", "loop the song", "put this song on repeat", "put it on repeat",
    )
    private val repeatOff = setOf(
        "repeat off", "turn off repeat", "turn repeat off", "disable repeat", "stop repeating", "no repeat", "stop looping",
    )

    private fun media(text: String): Command? {
        when (text) {
            in nowPlaying -> return Command.NowPlaying
            in likeSong -> return Command.LikeSong
            in shuffleOn -> return Command.Shuffle(true)
            in shuffleOff -> return Command.Shuffle(false)
            in repeatOn -> return Command.Repeat(true)
            in repeatOff -> return Command.Repeat(false)
        }
        val action = when (text) {
            "pause", "pause music", "pause the music", "pause song", "pause the song", "pause media", "pause playback",
            "pause it", "stop music", "stop the music", "stop playback", "stop playing", "stop the song",
            -> MediaAction.PAUSE
            "resume", "resume music", "resume the music", "resume playback", "resume song", "unpause", "play music",
            "continue playing", "continue the music", "play media", "keep playing",
            -> MediaAction.PLAY
            "next song", "next track", "skip song", "skip track", "skip this song", "skip this track",
            "play next song", "play the next song", "skip the song",
            -> MediaAction.NEXT
            "previous", "previous song", "previous track", "last song", "last track", "play previous song",
            "play the previous song", "go back a song", "back a song",
            -> MediaAction.PREVIOUS
            else -> return null
        }
        return Command.Media(action)
    }

    private val musicLead = Regex(
        "^(?:play|playing|put on|listen to|i want to listen to|start playing|shuffle)" +
            // "the" stays part of the title: "the beatles", "the number of the beast".
            "(?: me)?(?: (some songs by|some music by|something by|anything by|songs by|music by|the artist|the band|" +
            "the song|the track|the single|the album|the record|the playlist|my playlist|playlist|some|a few))? (.+)$",
    )
    private val musicApp: Regex by lazy {
        Regex("^(.+?) (?:on|in|with|using|from|via) (${MusicApp.allAliases.joinToString("|") { Regex.escape(it) }})$")
    }

    /** What follows "play" that isn't music: Play Store and friends, or the media keys above. */
    private val notMusic = setOf(
        "store", "games", "books", "movies", "console", "music", "media", "it", "something", "anything",
        "next", "previous", "back", "again",
    )
    private val likedSongs = setOf(
        "my liked songs", "liked songs", "my liked songs playlist", "the liked songs", "my likes", "my favorites",
        "my favourites", "my favorite songs", "my favourite songs", "my saved songs", "my favorite music",
        "my favourite music",
    )
    private val namedPlaylist = Regex("^(?:my |the )?(.+?) playlist$")
    private val playlistNamed = Regex("^(?:my |the )?playlist (?:called |named )?(.+)$")

    /** "fear of the dark by iron maiden"; the last "by" counts, so "stand by me by ben e king" works. */
    private val byArtist = Regex("^(.+) by (.+)$")

    /** What follows "by" in titles rather than an artist: "stand by me", "by my side". */
    private val notArtists = setOf("me", "you", "us", "him", "her", "them", "my side", "your side", "myself", "yourself", "now")

    private fun music(text: String): Command? {
        val lead = musicLead.matchEntire(text) ?: return null
        val qualifier = lead.groupValues[1]
        val rest = lead.groupValues[2].trim()
        val withApp = musicApp.matchEntire(rest)
        val spoken = (withApp?.groupValues?.get(1) ?: rest).removePrefix("some ").trim()
        val app = withApp?.groupValues?.get(2)?.let(MusicApp::fromName)
        if (spoken.isEmpty() || spoken in notMusic) return null
        // "play spotify" means open it, not search Spotify for "spotify".
        if (app == null && qualifier.isEmpty()) MusicApp.fromName(spoken)?.let { return Command.OpenApp(it.label) }
        if (spoken in likedSongs) return Command.PlayMusic(spoken, app, MusicKind.LIKED)

        val kind = when (qualifier) {
            "the song", "the track", "the single" -> MusicKind.SONG
            "the album", "the record" -> MusicKind.ALBUM
            "the playlist", "my playlist", "playlist" -> MusicKind.PLAYLIST
            "", "some", "a few" -> MusicKind.ANY
            else -> MusicKind.ARTIST
        }
        when (kind) {
            MusicKind.PLAYLIST -> {
                val name = spoken.removePrefix("called ").removePrefix("named ").removeSuffix(" playlist").trim()
                return Command.PlayMusic(name.ifEmpty { return null }, app, MusicKind.PLAYLIST)
            }
            MusicKind.ANY -> {
                // "my workout playlist", "playlist called road trip"
                (namedPlaylist.matchEntire(spoken) ?: playlistNamed.matchEntire(spoken))?.let { m ->
                    val name = m.groupValues[1].trim()
                    if (name !in setOf("the", "my", "a")) return Command.PlayMusic(name, app, MusicKind.PLAYLIST)
                }
            }
            else -> Unit
        }
        if (kind != MusicKind.ARTIST) {
            byArtist.matchEntire(spoken)?.let { m ->
                val title = m.groupValues[1].trim()
                val artist = m.groupValues[2].trim()
                if (title.isNotEmpty() && artist !in notArtists) {
                    return Command.PlayMusic(title, app, if (kind == MusicKind.ANY) MusicKind.SONG else kind, artist)
                }
            }
        }
        return Command.PlayMusic(spoken, app, kind)
    }
}
