package com.bestassistant.integration

// Read by the parser too ("play the album ..."): plain Kotlin, so it lives in :core with it. The rest
// of how integrations play music is in :integration-api.

/** What a "play ..." request names; [ANY] when the user didn't say. [LIKED] is the user's liked songs. */
enum class MusicKind { ANY, ARTIST, SONG, ALBUM, PLAYLIST, LIKED }
