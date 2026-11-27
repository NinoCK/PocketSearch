package com.bestassistant.skills.media

import com.bestassistant.commands.Command
import com.bestassistant.commands.MediaAction
import com.bestassistant.commands.MusicApp
import com.bestassistant.media.NowPlaying
import com.bestassistant.skills.Texts
import com.fastsearch.R
import java.util.Locale

/** What the music skills show ("Playing Iron Maiden on Spotify") and say. */
class MediaWords(private val texts: Texts) {

    private fun s(id: Int, vararg args: Any): String = texts.get(id, *args)

    fun media(action: MediaAction): String = s(
        when (action) {
            MediaAction.PLAY -> R.string.done_play
            MediaAction.PAUSE -> R.string.done_pause
            MediaAction.NEXT -> R.string.done_next
            MediaAction.PREVIOUS -> R.string.done_previous
        },
    )

    fun mediaReply(action: MediaAction): String = s(
        when (action) {
            MediaAction.PLAY -> R.string.say_play
            MediaAction.PAUSE -> R.string.say_pause
            MediaAction.NEXT -> R.string.say_next
            MediaAction.PREVIOUS -> R.string.say_previous
        },
    )

    /** Shown once the music app is asked to play: in [app], when there is one to ask. */
    fun playing(c: Command.PlayMusic, app: MusicApp?): String {
        val shown = listOfNotNull(c.query, c.artist).joinToString(" ")
        return if (app != null) s(R.string.done_play_music_app, shown, app.label) else s(R.string.done_play_music, shown)
    }

    fun playMusicReply(c: Command.PlayMusic): String {
        val what = c.query.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.getDefault()) } }
        val app = c.app
        return if (app != null) s(R.string.say_play_music_app, what, app.label) else s(R.string.say_play_music, what)
    }

    fun nowPlaying(playing: NowPlaying?): String = when {
        playing == null -> s(R.string.say_nothing_playing)
        playing.artist != null -> s(R.string.say_now_playing_artist, playing.title, playing.artist)
        else -> s(R.string.say_now_playing, playing.title)
    }

    fun liked(): String = s(R.string.done_liked)

    fun likeFailed(): String = s(R.string.error_like)

    fun likedReply(): String = s(R.string.say_liked)

    fun shuffleReply(on: Boolean): String = s(if (on) R.string.say_shuffle_on else R.string.say_shuffle_off)

    fun repeatReply(on: Boolean): String = s(if (on) R.string.say_repeat_on else R.string.say_repeat_off)

    fun noAccess(): String = s(R.string.error_media_access)

    fun noPlayer(): String = s(R.string.error_no_player)
}
