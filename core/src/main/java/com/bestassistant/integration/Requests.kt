package com.bestassistant.integration

// The part of the integrations' contract that the parser reads: plain Kotlin, so it lives in :core
// with the parser. The rest of the contract is in :integration-api.

/**
 * Finds an integration's requests in what the user said. PocketSearch asks at two points in its own order
 * of matching ([Slot]), always with [text] already normalised: lowercase, without "please" and the like.
 */
fun interface RequestParser {
    fun parse(text: String, slot: Slot): Request?
}

/** Where in PocketSearch's own order of matching an integration is asked about what was said. */
enum class Slot {
    /**
     * Right after the phone's own controls (timers, alarms, the torch, volume, play and pause),
     * before music, weather, the clock and the rest: for requests that read like those
     * ("put the AC on cool" is no song, "what's the temperature in the bedroom" no weather).
     */
    EARLY,

    /** After everything PocketSearch does itself, just before it searches the web for what was said. */
    LATE,
}

/** A request an integration found; its own data class, which only it reads. */
interface Request
