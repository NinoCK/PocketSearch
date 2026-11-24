package com.fastsearch

import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.integration.Integration
import com.bestassistant.integrations.Integrations
import com.bestassistant.routines.Routine
import com.bestassistant.routines.Routines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What requests mean with what is installed: PocketSearch's own matchers, the installed
 * [integrations] at their slots in [Integrations.ORDER], and the user's [routines] first.
 */
fun installedRouter(integrations: List<Integration>, routines: List<Routine>): CommandRouter {
    val parsers = Integrations.inOrder(integrations).mapNotNull { integration -> integration.parser?.let { integration.id to it } }
    return CommandRouter(MatcherOrder.installed(parsers, Routines.triggers(routines)))
}

/**
 * The [installedRouter] for what [integrations] and [routines] hold, built again in [scope] when
 * either changes. Its first value is built right away from what they hold now, so the very first
 * request (straight from the wake word, say) already knows what is installed.
 */
fun installedRouters(
    integrations: StateFlow<List<Integration>>,
    routines: StateFlow<List<Routine>>,
    scope: CoroutineScope,
): StateFlow<CommandRouter> =
    combine(integrations, routines) { installed, saved -> installedRouter(installed, saved) }
        .stateIn(scope, SharingStarted.Eagerly, installedRouter(integrations.value, routines.value))
