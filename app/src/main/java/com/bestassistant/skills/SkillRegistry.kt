package com.bestassistant.skills

import com.bestassistant.commands.Command

/** Every skill, by the command it serves: exactly one for each kind of [Command]. */
class SkillRegistry(skills: List<Skill<*>>) {

    /** Every skill. */
    val all: List<Skill<*>> = skills

    private val byType = skills.associateBy { it.type }

    init {
        require(byType.size == skills.size) {
            "More than one skill serves " + skills.groupBy { it.type }.filterValues { it.size > 1 }.keys.joinToString { it.java.simpleName }
        }
    }

    fun of(c: Command): Skill<*> = byType[c::class] ?: error("No skill serves ${c::class.simpleName}")

    /** The skill of type [S]: for a screen that shows that skill's own answers. */
    inline fun <reified S : Skill<*>> get(): S = all.filterIsInstance<S>().single()

    /** What [c] needs before it can run. */
    @Suppress("UNCHECKED_CAST")
    fun needs(c: Command): Set<Requirement> = (of(c) as Skill<Command>).needs(c)
}

/** Does something on its own when the user presses Enter. */
fun Command.isSelfContained(skills: SkillRegistry): Boolean = skills.of(this).kind == Kind.ACTION

/** Only meaningful once a contact has been found for it. */
fun Command.needsContact(skills: SkillRegistry): Boolean = skills.of(this).kind == Kind.NEEDS_CONTACT

/** Recognised with enough confidence that web suggestions for the text would be noise. */
fun Command.isConfident(skills: SkillRegistry): Boolean = skills.of(this).kind.let { it != Kind.OPEN_APP && it != Kind.NEEDS_CONTACT }

/** Drives another app's player, which needs media control (notification access). */
fun Command.usesMediaSession(skills: SkillRegistry): Boolean = Requirement.MEDIA_SESSION in skills.needs(this)

/** An answer shown on screen and read out on Enter (rather than an action). */
fun Command.isInformation(skills: SkillRegistry): Boolean = skills.of(this).kind == Kind.INFORMATION

/** Needs to know where the phone is: asks for location access first. */
fun Command.needsLocation(skills: SkillRegistry): Boolean = Requirement.LOCATION in skills.needs(this)

/** Reads the calendar (adding an event also writes to it). */
fun Command.needsCalendar(skills: SkillRegistry): Boolean = Requirement.CALENDAR_READ in skills.needs(this)

/** Reads the call history. */
fun Command.needsCallLog(skills: SkillRegistry): Boolean = Requirement.CALL_LOG in skills.needs(this)
