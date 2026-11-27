package com.bestassistant.device

import com.bestassistant.commands.Command
import com.bestassistant.integration.Integration
import com.bestassistant.integration.Step
import com.bestassistant.integrations.Integrations

/**
 * Offers a spoken request nothing else understood to the installed integrations. Every request
 * PocketSearch understands is run by its skill.
 */
class CommandRunner(private val integrations: Integrations) {

    /** Whether a spoken request nothing else understood may be offered to an integration ([tryIntegrations]). */
    val takesUnknown: Boolean get() = integrations.takesUnknown

    /**
     * A spoken request nothing else understood, offered to the installed integrations ("close the
     * living room blinds" for Home Assistant). Null when none understands it either.
     */
    suspend fun tryIntegrations(said: String): Step? = integrations.fallback(said)
}

/**
 * How an integration's [command] runs: by the integration while it's [installed]. Once it has been
 * removed (while its request was on screen, say), it's [removed] that is said, rather than a crash.
 */
internal fun planIntegration(command: Command.Integration, installed: (String) -> Integration?, removed: () -> String): Step =
    installed(command.integration)?.plan(command.request) ?: Step.Failed(removed())
