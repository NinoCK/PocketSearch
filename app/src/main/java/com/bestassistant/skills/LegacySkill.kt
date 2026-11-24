package com.bestassistant.skills

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.device.CommandRunner
import com.bestassistant.integration.Step
import com.bestassistant.speech.Responder
import com.fastsearch.data.Contact
import kotlin.reflect.KClass

/**
 * Temporary: a command that has no skill of its own yet, planned by [CommandRunner] and answered by
 * [Responder] as before. Goes once every command has moved into its skill.
 */
class LegacySkill<C : Command>(
    override val type: KClass<C>,
    override val kind: Kind,
    private val runner: CommandRunner,
    private val responder: Responder,
) : Skill<C> {

    override val id: String = "legacy." + type.simpleName

    override val matchers: List<Matcher> = emptyList()

    override fun needs(c: C): Set<Requirement> = buildSet {
        if (c.needsLocation) add(Requirement.LOCATION)
        if (c.needsCalendar) add(Requirement.CALENDAR_READ)
        if (c is Command.AddEvent) add(Requirement.CALENDAR_WRITE)
        if (c.needsCallLog) add(Requirement.CALL_LOG)
        if (c is Command.Remind) add(Requirement.NOTIFICATIONS)
        if (c.usesMediaSession) add(Requirement.MEDIA_SESSION)
    }

    override fun plan(c: C, contact: Contact?): Step = runner.plan(c, contact)

    override fun reply(c: C, contact: Contact?): String? = responder.forCommand(c, contact, torchOn = runner.isTorchOn)

    companion object {
        /** The commands still run the old way, each as a skill of its own. */
        fun all(runner: CommandRunner, responder: Responder): List<Skill<*>> {
            fun <C : Command> legacy(type: KClass<C>, kind: Kind) = LegacySkill(type, kind, runner, responder)
            return listOf(
                legacy(Command.SetAlarm::class, Kind.ACTION),
                legacy(Command.ShowAlarms::class, Kind.ACTION),
                legacy(Command.SetTimer::class, Kind.ACTION),
                legacy(Command.ShowTimers::class, Kind.ACTION),
                legacy(Command.DismissAlarm::class, Kind.ACTION),
                legacy(Command.SnoozeAlarm::class, Kind.ACTION),
                legacy(Command.StopTimer::class, Kind.ACTION),
                legacy(Command.Battery::class, Kind.INFORMATION),
                legacy(Command.DaysUntil::class, Kind.INFORMATION),
                legacy(Command.WhatDay::class, Kind.INFORMATION),
                legacy(Command.Chance::class, Kind.ACTION),
                legacy(Command.Currency::class, Kind.INFORMATION),
                legacy(Command.Define::class, Kind.INFORMATION),
                legacy(Command.Spell::class, Kind.INFORMATION),
                legacy(Command.Agenda::class, Kind.INFORMATION),
                legacy(Command.NextEvent::class, Kind.INFORMATION),
                legacy(Command.AddEvent::class, Kind.ACTION),
                legacy(Command.Brightness::class, Kind.ACTION),
                legacy(Command.Ringer::class, Kind.ACTION),
                legacy(Command.Routine::class, Kind.ACTION),
                legacy(Command.MissedCalls::class, Kind.INFORMATION),
                legacy(Command.CallBack::class, Kind.ACTION),
                legacy(Command.Flashlight::class, Kind.ACTION),
                legacy(Command.Volume::class, Kind.ACTION),
                legacy(Command.Media::class, Kind.ACTION),
                legacy(Command.NowPlaying::class, Kind.ACTION),
                legacy(Command.LikeSong::class, Kind.ACTION),
                legacy(Command.Shuffle::class, Kind.ACTION),
                legacy(Command.Repeat::class, Kind.ACTION),
                legacy(Command.Weather::class, Kind.INFORMATION),
                legacy(Command.Clock::class, Kind.INFORMATION),
                legacy(Command.Convert::class, Kind.INFORMATION),
                legacy(Command.Call::class, Kind.NEEDS_CONTACT),
                legacy(Command.DialNumber::class, Kind.ACTION),
                legacy(Command.Message::class, Kind.NEEDS_CONTACT),
                legacy(Command.OpenApp::class, Kind.OPEN_APP),
                legacy(Command.PlayMusic::class, Kind.ACTION),
                legacy(Command.Lookup::class, Kind.INFORMATION),
                legacy(Command.Navigate::class, Kind.ACTION),
                legacy(Command.WebSearch::class, Kind.ACTION),
                legacy(Command.YouTubeSearch::class, Kind.ACTION),
                legacy(Command.Remind::class, Kind.ACTION),
                legacy(Command.ShowReminders::class, Kind.ACTION),
                legacy(Command.CancelReminders::class, Kind.ACTION),
                legacy(Command.NameDays::class, Kind.INFORMATION),
                legacy(Command.NameDay::class, Kind.INFORMATION),
                legacy(Command.SaveParking::class, Kind.ACTION),
                legacy(Command.FindCar::class, Kind.ACTION),
                legacy(Command.ShareLocation::class, Kind.NEEDS_CONTACT),
                legacy(Command.Integration::class, Kind.ACTION),
                legacy(Command.Camera::class, Kind.ACTION),
                legacy(Command.OpenPanel::class, Kind.ACTION),
            )
        }
    }
}
