<p align="center"><img src="docs/logo.png" width="128" alt="PocketSearch logo"></p>

# PocketSearch

A privacy-first replacement for the default Android assistant (Gemini). It's built on
FastSearch, an earlier search-bar app: say **“ok Pocket”** or invoke the assistant gesture and
the frosted search bar drops in, keyboard up and microphone already listening. Speak or type, and
PocketSearch either searches (apps, contacts, maths, web) or **does what you asked and tells you
so out loud**: sets alarms and timers, plays music on Spotify,
reads the weather, answers "what is…" from Wikipedia, toggles the flashlight, controls volume and
media, converts units, tells the time anywhere, and calls and texts people. In English.

**No AI answers anything.** Requests are understood with deterministic rules on the device, and
every reply is a fixed sentence template filled in with facts: "Splendid choice. Playing Iron
Maiden on Spotify." "Right now in London it is 18 degrees and partly cloudy." The same words
always do the same thing and get the same kind of answer. (Speech recognition, the wake word and
text-to-speech are the usual on-device speech engines; they turn sound into text and back, nothing
more.)

## What you can say

| Area | Say | How it runs |
|---|---|---|
| Music | `play iron maiden on spotify`, `put on lofi beats` | opens Spotify on the artist/song/album/saved playlist and presses play (optional helper), else `MEDIA_PLAY_FROM_SEARCH` |
| Player | `pause`, `next song`, `what's playing`, `like this song`, `shuffle on`, `repeat this song` | the active player's media session, or media keys |
| Wikipedia | `what is a quasar`, `who was ada lovelace` | Wikipedia in the assistant's language, then English |
| Weather | `weather tomorrow in paris`, `will it rain tomorrow` | Open-Meteo (keyless), coarse location |
| Alarms | `alarm 7am`, `wake me up in 30 minutes`, `alarm at 7 on weekdays` | `AlarmClock.ACTION_SET_ALARM` |
| Timers | `timer 5 min`, `10 minute pasta timer` | `AlarmClock.ACTION_SET_TIMER` |
| Sunrise & sunset | `what time is sunset`, `sunrise in paris tomorrow` | Open-Meteo, coarse location |
| Where you are | `where am I`, `save my parking location`, `take me to my car` | location, Android's address lookup |
| Repeating | `say that again` | the last reply |
| World clock | `time in tokyo` | `java.time`, offline |
| Conversions | `5 km to miles`, `inches to centimeters`, `5 foot 10 in cm` | offline table |
| Maths | `12*(3+4)`, `20 percent of 50` | offline calculator |
| Device | `flashlight`, `volume 40%`, `mute` | `CameraManager`, `AudioManager` |
| People | `call mom`, `text alex saying on my way` | dialer / SMS app, pre-filled |
| Apps & places | `open spotify`, `navigate to the airport` | launcher, `geo:` intent |
| Switches | `turn on wifi`, `do not disturb` | Settings panels (see Limitations) |
| Name days | `who celebrates today`, `when is Eleni's name day` | the Greek name-day calendar, offline |

Requests are understood in English. Names, songs and places keep their own spelling, and name days
also accept a name written in Greek ("when is Ελένη's name day").

With nothing typed, the panel shows suggested apps and **Try asking**, examples of requests to tap.
*Settings › Appearance › Show command hints* turns the examples off (on by default).

## Voice in, voice out

**Listening.** The overlay opens with the keyboard up *and* the microphone listening (*Settings ›
Listen when opened*). The mic button pulses with your voice and the transcript appears live in the
search bar. Start typing and it stops listening. When you finish speaking, the command runs by
itself. Speech recognition is the phone's own service, in-process (no popup), preferring its
offline model.

**Wake word.** *Settings › Wake word* listens for **“ok Pocket”** (or any English phrase you type)
with an offline [Vosk](https://alphacephei.com/vosk/) model, downloaded once (41 MB, checked
against a fixed SHA-256). Audio is decoded in memory and never stored or sent. It runs as a
microphone foreground service with a notification and the system mic indicator, and pauses while
the overlay is open. It needs *display over other apps* to pop up over other apps (otherwise it
posts a "tap to talk" notification). On the lock screen it asks you to unlock first. After a
reboot Android won't let it start listening by itself, so it posts a one-tap reminder.

**Speaking.** *Settings › Voice*: the phone's own offline text-to-speech voice, **Male** or
**Female**. Engines don't
say which voices are male, so each voice's pitch is measured once on the phone; if there's no
voice of the wanted kind (Google's Greek voice is female), the voice is resampled to move its
formants and pitch, with the engine speaking faster to keep the tempo. *Base voice* lists the
phone's voices labelled male/female. *Spoken replies* chooses when it talks: always, after voice
only, or never.

## Spotify

"Play X on Spotify" always opens Spotify and starts the music:

- **Artists, songs, albums** ("play iron maiden", "play fear of the dark by iron maiden", "play the
  album powerslave"): the Spotify ID is looked up on Wikidata (open
  data, no account or key; found IDs are kept on the phone) and Spotify opens that page.
- **Pressing play**, since Spotify doesn't start a page opened by another app (the old
  `spotify:...:play` link suffix is ignored, and so is a `playFromUri` or `playFromSearch` sent to
  Spotify's media session by an ordinary app: tested on Spotify 2026-11, delivered and ignored).
  No Client ID ships with the app, so it works the same for everyone:
  1. **Press play in Spotify** (the usual way, *Settings › Spotify › Starting music*): an
     accessibility helper limited to Spotify's windows. For up to 10 seconds after a request it
     finds the page's play button (not the mini player) and taps it once, unless the page already
     shows Pause, waiting until the page shows the requested name. On Android 13+ a sideloaded app
     needs *App info › ⋮ › Allow restricted settings* first. On Google Play an accessibility
     service used this way needs Play's accessibility declaration and review.
     **Broken by Spotify 9.2.2 (Nov 2026):** its play and shuffle buttons (and the mini player's)
     no longer appear in the accessibility tree, so the helper finds nothing to press.
  2. **Spotify's official connection** (advanced): a user who wants Spotify's App Remote SDK
     (`app/libs/spotify-app-remote-release-0.8.0.aar`) instead adds *their own* Client ID. *Connect*
     first asks for the user's OK with Spotify's sign-in library (`spotify-auth-release-2.1.0.aar`)
     from the settings screen: App Remote's own "allow" screen is opened from Spotify's background
     service, which recent Android versions block, and the connection then never answers. The
     settings screen walks through it: create a free app at developer.spotify.com/dashboard (tick
     Android), add the redirect URI `bestassistant://spotify-callback`, the package name
     `com.bestassistant.app` and the APK's SHA1 fingerprint (all shown with copy buttons), paste
     the Client ID, tap Connect and allow it in Spotify. Since Feb 2026 Spotify requires the
     registering account to have Premium and allows up to 5 users per Client ID, which is why no
     Client ID ships with the app. When set up, it's used before the helper. Dashboard changes take
     a few minutes to reach Spotify: until then *Connect* fails with
     `AUTHENTICATION_SERVICE_UNAVAILABLE`, which is also what a wrong fingerprint gives.

  With neither, Spotify opens on the right page and you tap play.
- **Your playlists** ("play my road trip playlist"): Spotify doesn't let
  other apps list them without its Web API, so save the ones you want under *Settings › Spotify
  playlists* (Share › Copy link in Spotify, then Add playlist). "Play my liked songs" opens Liked Songs.
- **Anything else**, or when the lookup is slow or offline: `MEDIA_PLAY_FROM_SEARCH` with what kind of
  thing was asked for (artist, song, album, playlist), then Spotify's own search as a last resort.

With **media control** allowed (*Settings › Media control*, which Android calls "notification
access"; notifications are never read), the assistant also checks that something new started
playing and, if not, asks Spotify's media session directly. "What's playing", "like this song",
shuffle and repeat use the media session too, for Spotify and other players.

Queueing, playing on another device or reading your library would need Spotify's Web API on top
of the Client ID. That isn't built.

## Themed icons

*Settings › Appearance › Themed icons* (Android 13+) draws the app icons in the results in the
theme's colours, the same way PocketLauncher does. **Apps that support it**: apps that ship a
monochrome icon show it in the theme's on-primary-container colour on its primary container, and
the others keep their own icon. **All apps**: every other app gets one too, a glyph made from its
own icon (its logo against the icon's background, or its silhouette), or a two-tone version of the
icon when it has no clear shape. Icons keep the phone's icon shape and follow the theme, wallpaper
colours and dark mode included. They're drawn in the background and kept in memory like the
other icons. Off by default.

## Pocket cards in PocketLauncher

PocketLauncher's left panel can show **Pocket cards**: small cards that Pocket apps supply as data
and the launcher draws in its own style. PocketSearch offers three, from what it already keeps:

- **Reminders**: the next five reminders with their times; a tap opens the assistant on "show my reminders".
- **Parking**: where you parked and since when, with *Navigate* (a map at the spot) and *Clear*
  (forgets the spot, without opening the app). With nothing saved the card says so.
- **Routines**: up to four of your routines as buttons that run them without opening PocketSearch
  (replies are read out when *Spoken replies* is *Always*, otherwise shown briefly).

The cards come through a content provider (`<applicationId>.pocketcards`) that answers only the
phone's default home app and nobody else, with no network use. *Settings › Assistant › Show cards
in PocketLauncher* (on by default) turns it off: the provider then offers no cards. The contract is
in [docs/contracts/pocket-cards.md](docs/contracts/pocket-cards.md).

## With PocketLauncher

When PocketLauncher is the home app, the app results
match its drawer:
- apps **hidden** there are left out of the results and the suggestions;
- apps **renamed** there show the name given in the launcher, and are found by it and by their own;
- the apps' **shortcuts** (those in their long-press menus, and those placed on home) show among
  the app results, with the app's icon and a shortcut mark, found by their labels as you type
  (not for commands such as "open …"). Only the home app may open another app's shortcuts, so a
  tap asks PocketLauncher to open it.

PocketLauncher shares this through a content provider that answers only PocketSearch, and only
while its *Share with PocketSearch* setting (Settings › Search) is on. PocketSearch reads it in the
background, keeps a copy so results never wait for it, reads again each time it opens and whenever
the launcher says something changed, and drops the copy when the launcher stops sharing. Nothing
changes with another home app. The contract is in
[`docs/contracts/pocketsearch-launcher-state.md`](docs/contracts/pocketsearch-launcher-state.md).

## Build and install

Requirements: JDK 17+ and the Android SDK (platform 37). The Gradle wrapper is included.

```bash
./gradlew assembleRelease
```

Release builds are signed with `keystore/bestassistant-release.jks` when `keystore/keystore.properties`
exists (both are kept out of version control; **back the folder up**: without it you can't ship an
update that installs over the shared APK, and everyone's Spotify registration would need a new
fingerprint). Without it they fall back to the debug key. Its SHA1 fingerprint is
`92:58:28:4D:84:63:42:62:30:A4:D3:88:9B:91:D8:89:A7:DE:C7:22`; the app also shows it in
*Settings › Spotify connection*.

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

```bash
adb shell cmd role add-role-holder android.app.role.ASSISTANT com.bestassistant.app
```

`./gradlew testDebugUnitTest` runs the unit tests: the command parser (hundreds of phrases,
including ones that must stay ordinary searches), the wake-phrase matcher,
the pitch detector and voice reshaping, the wake chirp and WAV reader, Wikipedia parsing,
the calculator, the fuzzy matcher and the themed icons' glyph maths.

The release APK is about 34 MB, almost all of it the offline wake word's native speech library
for three CPU types (arm64, armv7, x86_64).

## How it works

```
app/src/main/java/
├── com/bestassistant/
│   ├── commands/       Pure Kotlin, unit-tested
│   │   ├── CommandParser.kt        English: text -> Command (or null = ordinary search)
│   │   ├── Command.kt              the command model, music apps
│   │   ├── Spoken.kt               numbers, durations, clock times
│   │   ├── UnitConverter.kt        offline unit conversion
│   │   └── WorldClock.kt           place -> time zone
│   ├── language/AppLanguage.kt     assistant language: resources, formatting, speech
│   ├── listen/VoiceInput.kt        in-process speech recognition, live transcript, mic level
│   ├── wake/
│   │   ├── WakePhrase.kt           finds the wake phrase in a transcript (tested on recordings)
│   │   ├── WakeModel.kt            downloads and verifies the offline model
│   │   └── WakeWordService.kt      microphone foreground service, opens the overlay
│   ├── media/
│   │   ├── MediaControl.kt         media sessions: like, shuffle, now playing, play fallback
│   │   ├── SpotifyCatalog.kt       artist/song/album -> Spotify ID via Wikidata
│   │   ├── SavedPlaylists.kt       the user's saved Spotify playlists
│   │   ├── SpotifyRemote.kt        Spotify App Remote with the user's own Client ID
│   │   ├── SpotifyPlayService.kt   optional helper that taps Spotify's play button
│   │   └── MusicNames.kt           name matching (Greek endings) and Spotify link parsing
│   ├── speech/
│   │   ├── Responder.kt            the reply template for every scenario
│   │   ├── Speaker.kt              text-to-speech, voice choice, streaming playback
│   │   ├── VoiceGender.kt          male/female
│   │   ├── Chirp.kt                the wake chirp
│   │   ├── Pitch.kt                pitch measurement and male/female resampling
│   │   └── Wav.kt                  reads synthesised speech
│   ├── device/                     Command -> intents / CameraManager / AudioManager
│   ├── weather/                    Open-Meteo forecast + geocoding
│   └── wiki/                       Wikipedia search + summary
└── com/fastsearch/                 The FastSearch search bar, extended
```

## Privacy

- Requests are parsed on the device. Alarms, timers, the torch, volume, media, conversions,
  clocks, apps, contacts and calculations never leave the phone.
- The wake word is heard by an offline model on the phone. The only network use is the one-time
  model download from alphacephei.com.
- "Where am I" sends your location to the phone's own address lookup (Google's, or its maker's).
- Weather (and sunrise and sunset) sends the city name or your location **rounded to about 1 km** to Open-Meteo. "What
  is…" questions send the topic to Wikipedia. Both can be turned off.
- Asking Spotify for an artist, song or album sends that name to Wikidata once, to find its
  Spotify page; the answer is kept on the phone. Saved playlists never leave it.
- The optional Spotify connection talks only to the Spotify app on the phone, using the user's
  own Client ID; PocketSearch itself sends nothing to Spotify's servers.
- The optional "press play in Spotify" helper is an accessibility service limited to Spotify. It
  looks at Spotify's screen only for a few seconds after you ask to play something, taps one
  button, and stores or sends nothing.
- Pocket cards give your reminders, parking spot and routines to the phone's home app only (the provider checks
  who is asking), and only while *Show cards in PocketLauncher* is on.
- Web suggestions and instant answers send what you type to DuckDuckGo, as in FastSearch.
- What PocketLauncher shares (its hidden apps, names and shortcuts) comes over a provider on the
  phone. The copy PocketSearch keeps stays in its private storage and is left out of backups.
- Voice requests use the system recognizer, preferring offline recognition. Replies use an
  on-device text-to-speech voice.
- Permissions are requested only when a feature needs them: contacts, coarse location,
  microphone, notifications (the wake word's status), display over other apps (the wake word),
  notification access (media control). Calls open the dialer pre-filled, so there's no
  `CALL_PHONE` permission.

## Limitations

- **Wi-Fi, Bluetooth, mobile data and airplane mode can't be toggled by a normal app** since
  Android 10. Those commands open the right panel instead; Shizuku/ADB is the natural next step.
- The wake word's offline model is English, so the wake phrase must be English words.
- The wake word costs some battery and keeps the mic indicator on while it listens.
- Music needs the app installed and signed in. Without media control, each music app decides
  whether "search and play" starts playing or only shows results.
- The flashlight stays on while the app's process is alive.
- The rest of FastSearch's limitations apply: the assistant role is user-selected, and some
  Samsung side keys only launch Bixby or Gemini.
