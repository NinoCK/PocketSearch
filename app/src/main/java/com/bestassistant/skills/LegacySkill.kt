package com.bestassistant.skills

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.device.CommandRunner
import com.bestassistant.integration.Step
import com.bestassistant.speech.Responder
import com.fastsearch.data.Contact
import kotlin.reflect.KClass

/**
 * A command not yet moved into a skill of its own: matched by [com.bestassistant.commands.CommandParser],
 * run by [CommandRunner] and answered by [Responder], as before. Temporary, until each has its skill.
 */
class LegacySkill<C : Command>(
    override val type: KClass<C>,
    override val kind: Kind,
    private val requirements: Set<Requirement>,
    private val host: SkillHost,
) : Skill<C> {

    override val id: String = "legacy:" + type.java.simpleName

    override val matchers: List<Matcher> = emptyList()

    override fun needs(c: C): Set<Requirement> = requirements

    override fun plan(c: C, contact: Contact?): Step = host.commands.plan(c, contact)

    override fun reply(c: C, contact: Contact?): String? = host.responder.forCommand(c, contact, torchOn = host.commands.isTorchOn)

    companion object {

        /** Every command still served this way, with what it is and what it needs. */
        fun all(host: SkillHost): List<Skill<*>> {
            fun <C : Command> legacy(type: KClass<C>, kind: Kind = Kind.ACTION, vararg needs: Requirement): Skill<C> =
                LegacySkill(type, kind, needs.toSet(), host)
            return listOf<Skill<*>>(
                legacy(Command.SetAlarm::class),
                legacy(Command.ShowAlarms::class),
                legacy(Command.SetTimer::class),
                legacy(Command.ShowTimers::class),
                legacy(Command.DismissAlarm::class),
                legacy(Command.SnoozeAlarm::class),
                legacy(Command.StopTimer::class),
                legacy(Command.Battery::class, Kind.INFORMATION),
                legacy(Command.DaysUntil::class, Kind.INFORMATION),
                legacy(Command.WhatDay::class, Kind.INFORMATION),
                legacy(Command.Chance::class),
                legacy(Command.Currency::class, Kind.INFORMATION),
                legacy(Command.Define::class, Kind.INFORMATION),
                legacy(Command.Spell::class, Kind.INFORMATION),
                legacy(Command.Agenda::class, Kind.INFORMATION, Requirement.CALENDAR_READ),
                legacy(Command.NextEvent::class, Kind.INFORMATION, Requirement.CALENDAR_READ),
                legacy(Command.AddEvent::class, Kind.ACTION, Requirement.CALENDAR_READ, Requirement.CALENDAR_WRITE),
                legacy(Command.Brightness::class),
                legacy(Command.Ringer::class),
                legacy(Command.Routine::class),
                legacy(Command.MissedCalls::class, Kind.INFORMATION, Requirement.CALL_LOG),
                legacy(Command.CallBack::class, Kind.ACTION, Requirement.CALL_LOG),
                legacy(Command.Flashlight::class),
                legacy(Command.Volume::class),
                legacy(Command.Media::class),
                legacy(Command.NowPlaying::class, Kind.ACTION, Requirement.MEDIA_SESSION),
                legacy(Command.LikeSong::class, Kind.ACTION, Requirement.MEDIA_SESSION),
                legacy(Command.Shuffle::class, Kind.ACTION, Requirement.MEDIA_SESSION),
                legacy(Command.Repeat::class, Kind.ACTION, Requirement.MEDIA_SESSION),
                legacy(Command.Clock::class, Kind.INFORMATION),
                legacy(Command.Convert::class, Kind.INFORMATION),
                legacy(Command.Call::class, Kind.NEEDS_CONTACT, Requirement.CONTACT),
                legacy(Command.DialNumber::class),
                legacy(Command.Message::class, Kind.NEEDS_CONTACT, Requirement.CONTACT),
                legacy(Command.OpenApp::class, Kind.OPEN_APP),
                legacy(Command.PlayMusic::class),
                legacy(Command.Lookup::class, Kind.INFORMATION),
                legacy(Command.Navigate::class),
                legacy(Command.WebSearch::class),
                legacy(Command.YouTubeSearch::class),
                legacy(Command.Remind::class, Kind.ACTION, Requirement.NOTIFICATIONS),
                legacy(Command.ShowReminders::class),
                legacy(Command.CancelReminders::class),
                legacy(Command.NameDays::class, Kind.INFORMATION),
                legacy(Command.NameDay::class, Kind.INFORMATION),
                legacy(Command.SaveParking::class, Kind.ACTION, Requirement.LOCATION),
                legacy(Command.FindCar::class),
                legacy(Command.ShareLocation::class, Kind.NEEDS_CONTACT, Requirement.CONTACT, Requirement.LOCATION),
                legacy(Command.Integration::class),
                legacy(Command.Camera::class),
                legacy(Command.OpenPanel::class),
            )
        }
    }
}
