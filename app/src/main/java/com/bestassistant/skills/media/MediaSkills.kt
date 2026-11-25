package com.bestassistant.skills.media

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.MediaAction
import com.bestassistant.commands.MusicApp
import com.bestassistant.commands.MusicKind
import com.bestassistant.integration.MusicPage
import com.bestassistant.integration.Step
import com.bestassistant.integrations.Integrations
import com.bestassistant.media.MediaControl
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.Texts
import com.bestassistant.skills.hasApp
import com.bestassistant.skills.skillOf

/**
 * Music: the player's own controls (play, pause, skip, like, shuffle, repeat) through its media
 * session, and "play ..." in a music app, through an installed integration (Spotify) when there's one for that app.
 */
class MediaSkills(
    private val context: Context,
    texts: Texts,
    private val media: MediaControl,
    private val integrations: Integrations,
) {

    val words = MediaWords(texts)

    private val audio by lazy { context.getSystemService(AudioManager::class.java) }

    val mediaKeys = skillOf<Command.Media>(
        "media",
        matchers = listOf(CommandParser.matcher("media")),
        reply = { c, _ -> words.mediaReply(c.action) },
    ) { c, _ -> media(c.action) }

    val nowPlaying = skillOf<Command.NowPlaying>(
        "now_playing",
        needs = setOf(Requirement.MEDIA_SESSION),
        reply = { _, _ -> words.nowPlaying(media.nowPlaying()) },
    ) { _, _ -> withPlayer { Step.Done(null) } }

    val likeSong = skillOf<Command.LikeSong>(
        "like_song",
        needs = setOf(Requirement.MEDIA_SESSION),
        reply = { _, _ -> words.likedReply() },
    ) { _, _ -> withPlayer { if (media.like()) Step.Done(words.liked()) else Step.Failed(words.likeFailed()) } }

    val shuffle = skillOf<Command.Shuffle>(
        "shuffle",
        needs = setOf(Requirement.MEDIA_SESSION),
        reply = { c, _ -> words.shuffleReply(c.on) },
    ) { c, _ -> withPlayer { media.shuffle(c.on); Step.Done(null) } }

    val repeat = skillOf<Command.Repeat>(
        "repeat",
        needs = setOf(Requirement.MEDIA_SESSION),
        reply = { c, _ -> words.repeatReply(c.on) },
    ) { c, _ -> withPlayer { media.repeat(c.on); Step.Done(null) } }

    val playMusic = skillOf<Command.PlayMusic>(
        "play_music",
        matchers = listOf(CommandParser.matcher("music")),
        reply = { c, _ -> words.playMusicReply(c) },
    ) { c, _ -> playMusic(c) }

    /** In the order their matchers are asked: the player's controls before "play ..." ("play music" resumes). */
    val all: List<Skill<*>> = listOf(mediaKeys, nowPlaying, likeSong, shuffle, repeat, playMusic)

    private fun media(action: MediaAction): Step {
        // The active player's own controls when allowed; otherwise a media key, which Android
        // routes to the last player.
        val transport = when (action) {
            MediaAction.PLAY -> MediaControl.Transport.PLAY
            MediaAction.PAUSE -> MediaControl.Transport.PAUSE
            MediaAction.NEXT -> MediaControl.Transport.NEXT
            MediaAction.PREVIOUS -> MediaControl.Transport.PREVIOUS
        }
        val code = when (action) {
            MediaAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        if (!media.transport(transport)) {
            val time = SystemClock.uptimeMillis()
            audio.dispatchMediaKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_DOWN, code, 0))
            audio.dispatchMediaKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_UP, code, 0))
        }
        return Step.Done(words.media(action))
    }

    /** Commands that act on the current player need media control and a player. */
    private inline fun withPlayer(run: () -> Step): Step = when {
        !media.hasAccess() -> Step.Failed(words.noAccess())
        media.active() == null -> Step.Failed(words.noPlayer())
        else -> run()
    }

    /**
     * Always opens the music app, so the user sees it react. When an installed integration plays
     * music in that app (Spotify), it finds the app's own page for what was asked for (the artist,
     * song, album or a saved playlist), which is opened and started. Otherwise, and for other
     * apps, "search and play" (MEDIA_PLAY_FROM_SEARCH, what Google Assistant used) with what kind
     * of thing was asked for. If the app opens but doesn't start anything, its media session is asked directly.
     */
    private fun playMusic(command: Command.PlayMusic): Step {
        val app = command.app ?: context.defaultMusicApp()
        val search = searchIntent(command)
        val query = search.getStringExtra(SearchManager.QUERY).orEmpty()
        val confirmation = words.playing(command, app)
        when (app) {
            null -> return Step.Launch(listOf(search), confirmation)
            // YouTube itself is video: open its search instead.
            MusicApp.YOUTUBE -> return Step.Launch(
                listOf(
                    Intent(Intent.ACTION_SEARCH).setPackage(app.packageName).putExtra(SearchManager.QUERY, query),
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))),
                ),
                confirmation,
            )
            else -> Unit
        }
        val service = integrations.music(app.packageName)
        val intents = listOfNotNull(
            Intent(search).setPackage(app.packageName),
            // If the app ignores the play intent, at least land on its search.
            service?.search(query),
            search,
        )
        val before = media.snapshot(app.packageName)
        // Set by the lookup, read by the follow-up: the page that was opened, if one was found.
        var page: MusicPage? = null
        val followUp: suspend () -> Unit = {
            val opened = page
            if (service?.start(opened) != true) {
                media.makeSurePlaying(app.packageName, before, opened?.media?.let(Uri::parse), query, search.extras ?: Bundle())
            }
        }
        if (service == null) return Step.Launch(intents, confirmation, then = followUp)
        return Step.Launch(
            intents,
            confirmation,
            then = followUp,
            lookup = {
                val found = service.find(command.query, command.kind, command.artist)
                page = found
                listOfNotNull(found?.let(service::open))
            },
        )
    }

    /** "Search and play", with the kind of thing asked for so the app can pick an artist over a song. */
    private fun searchIntent(command: Command.PlayMusic): Intent {
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
        val (focus, query) = when (command.kind) {
            MusicKind.ANY -> "vnd.android.cursor.item/*" to command.query
            MusicKind.ARTIST -> {
                intent.putExtra(MediaStore.EXTRA_MEDIA_ARTIST, command.query)
                "vnd.android.cursor.item/artist" to command.query
            }
            MusicKind.SONG -> {
                intent.putExtra(MediaStore.EXTRA_MEDIA_TITLE, command.query)
                command.artist?.let { intent.putExtra(MediaStore.EXTRA_MEDIA_ARTIST, it) }
                "vnd.android.cursor.item/audio" to listOfNotNull(command.query, command.artist).joinToString(" ")
            }
            MusicKind.ALBUM -> {
                intent.putExtra(MediaStore.EXTRA_MEDIA_ALBUM, command.query)
                command.artist?.let { intent.putExtra(MediaStore.EXTRA_MEDIA_ARTIST, it) }
                "vnd.android.cursor.item/album" to listOfNotNull(command.query, command.artist).joinToString(" ")
            }
            MusicKind.PLAYLIST -> {
                intent.putExtra(MediaStore.EXTRA_MEDIA_PLAYLIST, command.query)
                "vnd.android.cursor.item/playlist" to command.query
            }
            MusicKind.LIKED -> {
                intent.putExtra(MediaStore.EXTRA_MEDIA_PLAYLIST, LIKED_SONGS)
                "vnd.android.cursor.item/playlist" to LIKED_SONGS
            }
        }
        return intent.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, focus).putExtra(SearchManager.QUERY, query)
    }

    private companion object {
        /** What Spotify and most players call the user's likes, for "search and play". */
        const val LIKED_SONGS = "Liked Songs"
    }
}

/** The music app to use when the user didn't name one: the first of the known ones that's installed. */
fun Context.defaultMusicApp(): MusicApp? = MUSIC_PREFERENCE.firstOrNull { hasApp(it.packageName) }

private val MUSIC_PREFERENCE = listOf(
    MusicApp.SPOTIFY, MusicApp.YOUTUBE_MUSIC, MusicApp.DEEZER, MusicApp.APPLE_MUSIC,
    MusicApp.TIDAL, MusicApp.AMAZON_MUSIC, MusicApp.SOUNDCLOUD,
)
