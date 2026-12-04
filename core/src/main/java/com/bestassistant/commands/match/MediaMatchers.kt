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
        "shuffle the songs", "shuffle songs", "shuffle my music", "shuffle the music", "shuffle my songs", "shuffle everything",
    )
    private val shuffleOff = setOf(
        "shuffle off", "turn off shuffle", "turn shuffle off", "disable shuffle", "shuffle mode off", "stop shuffling",
        "stop shuffle", "no shuffle",
    )
    private val repeatOn = setOf(
        "repeat", "repeat on", "turn on repeat", "turn repeat on", "enable repeat", "repeat this song", "repeat the song",
        "repeat song", "loop this song", "loop the song", "repeat this", "loop this", "loop it", "repeat this track", "loop this track", "put this song on repeat", "put it on repeat",
    )
    private val repeatOff = setOf(
        "repeat off", "turn off repeat", "turn repeat off", "disable repeat", "stop repeating", "no repeat", "stop looping",
    )

    private const val A_SONG = "(?:song|track|tune|music)"
    private val whatSong = Regex(
        "^what(?:'s| is) (?:this|that|the) $A_SONG(?: called| playing)?$|^what(?:'s| is) the (?:name|title) of (?:this|that|the) $A_SONG$|" +
            "^(?:which|what) $A_SONG (?:is this|is that|is playing|is it|am i listening to)$|^who(?:'s| is) this (?:song |track )?by$|" +
            "^who (?:made|plays|wrote) this $A_SONG$",
    )
    private val likeIt = Regex(
        "^i (?:really )?(?:like|love) (?:this|the) (?:song|track)$|" +
            "^(?:add|save) (?:this|this song|this track|the song) to (?:my )?(?:favorites|favourites|favorite songs|favourite songs|likes|liked songs|library)$",
    )

    /** A player named instead of the music: "pause spotify", "resume spotify" ("play spotify" opens it). */
    private val player by lazy { MusicApp.allAliases.joinToString("|") { Regex.escape(it) } }
    private val pauseMusic by lazy {
        Regex(
            "^(?:pause|stop|stop playing|turn off|switch off|shut off) (?:the |my |this )?(?:music|song|track|playback|$player)$|" +
                "^(?:turn|switch) (?:the |my )?music off$|^music off$",
        )
    }
    private val resumeMusic by lazy {
        Regex(
            "^(?:resume|continue|unpause|continue playing)(?: the| my)? (?:music|song|track|playback|$player)$|" +
                "^(?:start|turn on|put on|play)(?: me)?(?: the| my| some)? (?:music|tunes)$|^(?:put|turn) (?:the |some |my )?music on$|" +
                "^play (?:me )?(?:a song|some songs|something|anything)$|^music on$",
        )
    }
    private val skipSong = Regex(
        "^skip(?: it| this| that| this one| that one)?$|^(?:the )?next one$|^(?:skip|go|jump) to the next (?:song|track|one)$|" +
            "^play (?:the )?next (?:one|track|song)$|^change (?:the |this )?(?:song|track)$",
    )
    private val lastSong = Regex(
        "^(?:go )?back to the (?:previous|last) (?:song|track|one)$|^(?:the )?previous one$|^play (?:the )?(?:previous|last) (?:one|track|song)$|" +
            "^go back (?:one|1|a) (?:song|track)$",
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
            else -> when {
                whatSong.matches(text) -> return Command.NowPlaying
                likeIt.matches(text) -> return Command.LikeSong
                pauseMusic.matches(text) -> MediaAction.PAUSE
                resumeMusic.matches(text) -> MediaAction.PLAY
                skipSong.matches(text) -> MediaAction.NEXT
                lastSong.matches(text) -> MediaAction.PREVIOUS
                else -> return null
            }
        }
        return Command.Media(action)
    }

    private val musicLead = Regex(
        "^(?:play|playing|put on|listen to|i want to listen to|let's listen to|let me listen to|hear|let me hear|let's hear|start playing|shuffle)" +
            // "the" stays part of the title: "the beatles", "the number of the beast".
            "(?: me)?(?: (some songs by|some music by|a song by|a song from|any song by|songs from|music from|something by|anything by|songs by|music by|the artist|the band|" +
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
    private val anyMusic = setOf("music", "media", "something", "anything", "a song", "songs")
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
        // "play some music on spotify": whatever it would play itself.
        if (app != null && spoken in anyMusic) return Command.OpenApp(app.label)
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
