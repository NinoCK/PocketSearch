package com.bestassistant.skills.routines

import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.integration.Step
import com.bestassistant.skills.Skill
import com.bestassistant.skills.skillOf

/**
 * "Good morning": a routine the user set up in settings. Its phrases come before everything else;
 * its steps are run one by one by the overlay (each by its own skill), so there is nothing to plan or say here.
 */
fun routineSkill(): Skill<Command.Routine> =
    skillOf<Command.Routine>("routine", matchers = listOf(CommandParser.matcher("routine"))) { _, _ -> Step.Done(null) }
