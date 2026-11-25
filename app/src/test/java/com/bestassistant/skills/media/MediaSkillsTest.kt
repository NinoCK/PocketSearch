package com.bestassistant.skills.media

import android.app.Application
import com.bestassistant.commands.Command
import com.bestassistant.commands.MediaAction
import com.bestassistant.commands.MusicApp
import com.bestassistant.commands.MusicKind
import com.bestassistant.media.NowPlaying
import com.bestassistant.skills.StringsXml
import com.bestassistant.skills.assertPhrases
import com.bestassistant.skills.assertSearches
import com.bestassistant.skills.replyTo
import com.bestassistant.skills.unused
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSkillsTest {

    private val music = MediaSkills(unused<Application>(), StringsXml(), unused(), unused())
    private val words = music.words

    @Test
    fun phrases() = assertPhrases(
        music.all,
        mapOf(
            "pause the music" to Command.Media(MediaAction.PAUSE),
            "next song" to Command.Media(MediaAction.NEXT),
            "hey pocket next song" to Command.Media(MediaAction.NEXT),
            "resume" to Command.Media(MediaAction.PLAY),
            "play music" to Command.Media(MediaAction.PLAY),
            "play next song" to Command.Media(MediaAction.NEXT),
            "what's playing?" to Command.NowPlaying,
            "what song is this" to Command.NowPlaying,
            "like this song" to Command.LikeSong,
            "add this to my liked songs" to Command.LikeSong,
            "turn on shuffle" to Command.Shuffle(true),
            "shuffle off" to Command.Shuffle(false),
            "repeat this song" to Command.Repeat(true),
            "stop repeating" to Command.Repeat(false),
            "play iron maiden on spotify" to Command.PlayMusic("iron maiden", MusicApp.SPOTIFY),
            "playing Iron maiden in spotify" to Command.PlayMusic("iron maiden", MusicApp.SPOTIFY),
            "play some Metallica on YouTube Music" to Command.PlayMusic("metallica", MusicApp.YOUTUBE_MUSIC),
            "put on lofi beats on youtube" to Command.PlayMusic("lofi beats", MusicApp.YOUTUBE),
            "I want to listen to some jazz" to Command.PlayMusic("jazz", null),
            "shuffle metallica" to Command.PlayMusic("metallica", null),
            "play the song fear of the dark by iron maiden on spotify" to
                Command.PlayMusic("fear of the dark", MusicApp.SPOTIFY, MusicKind.SONG, "iron maiden"),
            "play stand by me" to Command.PlayMusic("stand by me", null),
            "play the album powerslave" to Command.PlayMusic("powerslave", null, MusicKind.ALBUM),
            "play songs by metallica on spotify" to Command.PlayMusic("metallica", MusicApp.SPOTIFY, MusicKind.ARTIST),
            "play my workout playlist on spotify" to Command.PlayMusic("workout", MusicApp.SPOTIFY, MusicKind.PLAYLIST),
            "play my liked songs on spotify" to Command.PlayMusic("my liked songs", MusicApp.SPOTIFY, MusicKind.LIKED),
        ),
    )

    @Test
    fun nearMisses() = assertSearches("play", "next", "play store", "play games", "playstation", "youtube music", "spotify")

    @Test
    fun replies() {
        assertEquals("Playback paused.", music.mediaKeys.replyTo(Command.Media(MediaAction.PAUSE)))
        assertEquals("Resuming playback.", music.mediaKeys.replyTo(Command.Media(MediaAction.PLAY)))
        assertEquals("Returning to the previous track.", music.mediaKeys.replyTo(Command.Media(MediaAction.PREVIOUS)))
        assertEquals("Splendid choice. Playing Iron Maiden on Spotify.", music.playMusic.replyTo(Command.PlayMusic("iron maiden", MusicApp.SPOTIFY)))
        assertEquals("Splendid choice. Playing Jazz.", music.playMusic.replyTo(Command.PlayMusic("jazz", null)))
        assertEquals("Added to your liked songs. An excellent choice.", music.likeSong.replyTo(Command.LikeSong))
        assertEquals("Shuffle engaged.", music.shuffle.replyTo(Command.Shuffle(true)))
        assertEquals("Repeat disengaged.", music.repeat.replyTo(Command.Repeat(false)))
        assertEquals("This is Aces High, by Iron Maiden.", words.nowPlaying(NowPlaying("Aces High", "Iron Maiden", "com.spotify.music", true)))
        assertEquals("This is Aces High.", words.nowPlaying(NowPlaying("Aces High", null, "com.spotify.music", true)))
        assertEquals("Nothing is playing at the moment.", words.nowPlaying(null))
    }

    @Test
    fun whatStepsShow() {
        assertEquals("Paused", words.media(MediaAction.PAUSE))
        val song = Command.PlayMusic("fear of the dark", MusicApp.SPOTIFY, MusicKind.SONG, "iron maiden")
        assertEquals("Playing fear of the dark iron maiden on Spotify", words.playing(song, MusicApp.SPOTIFY))
        assertEquals("Playing jazz", words.playing(Command.PlayMusic("jazz", null), app = null))
        assertEquals("Added to your liked songs", words.liked())
        assertEquals("Nothing is playing right now.", words.noPlayer())
    }
}
