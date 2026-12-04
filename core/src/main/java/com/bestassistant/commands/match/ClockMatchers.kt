package com.bestassistant.commands.match

import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.Command
import com.bestassistant.commands.Spoken
import com.bestassistant.commands.match.Words.leftover
import com.bestassistant.commands.match.Words.words
import com.bestassistant.commands.route.Matcher
import java.time.LocalDate
import java.time.LocalDateTime

/** The clock app: timers, alarms, and stopping, snoozing or cancelling them. */
object ClockMatchers {

    val timer: Matcher = Matcher("timer") { timer(it.text) }
    val alarm: Matcher = Matcher("alarm") { alarm(it.text, it.now) }
    val clockControls: Matcher = Matcher("clockControls") { clockControls(it.text) }

    private val timerWord = Regex("\\b(?:timer|countdown)s?\\b")
    private val showTimers = Regex(
        "^(?:show (?:me )?|open |check |view |see |list )?(?:my |the |all )?(?:timers?|countdowns?)$|" +
            // Without a length, the clock app's timers are where one is picked; it's also the only place to pause one.
            "^(?:set|start|create|make|add|new|pause|resume|continue|restart|reset)(?: up)?(?: me)?(?: an?| the| my)?(?: new)? (?:timer|countdown)$|" +
            "^how (?:much time|much longer|long|many minutes)(?: is| are| do i have| have i got)?(?: left| remaining)? (?:on|in|for) (?:the |my )?(?:timer|countdown)$",
    )

    /** Other ways to say "countdown": "count down from 10 minutes", "time me for 5 minutes". */
    private val countDown = Regex("^(?:count down|time me)(?: from| for)?(?= )")
    private val timerFillers = setOf(
        "set", "start", "create", "make", "put", "begin", "add", "a", "an", "the", "my", "new", "me", "for",
        "of", "on", "to", "and", "with", "called", "named", "labeled", "labelled", "label", "timer", "countdown",
        "minute", "up",
    )

    private fun timer(said: String): Command? {
        val text = said.replace(countDown, "countdown")
        if (showTimers.matches(text)) return Command.ShowTimers
        if (!timerWord.containsMatchIn(text)) return null
        val window = longestDuration(words(text)) ?: return null
        val label = leftover(window.rest, timerFillers)
        if (window.seconds > MAX_TIMER_SECONDS) return null
        return Command.SetTimer(window.seconds, label)
    }

    private class DurationWindow(val seconds: Int, val rest: List<String>)

    /** The longest run of words that reads as a duration; the remaining words become the label. */
    private fun longestDuration(words: List<String>): DurationWindow? {
        for (length in words.size downTo 1) {
            for (start in 0..words.size - length) {
                val span = words.subList(start, start + length)
                // A lone number ("timer 5") means minutes; inside longer spans units are required.
                val seconds = Spoken.duration(span.joinToString(" "), bareNumberUnit = if (length == 1) 60 else null)
                    ?: continue
                return DurationWindow(seconds, words.subList(0, start) + words.subList(start + length, words.size))
            }
        }
        return null
    }

    private val alarmWord = Regex("\\b(?:alarm|wake me|wake up|get me up)\\b")
    private val showAlarms = Regex(
        "^(?:show (?:me )?|open |check |view |see |list |what are )?(?:my |the |all )?(?:my )?alarms?$|" +
            "^(?:set|create|make|add|new)(?: up)?(?: me)?(?: an?| the| my)?(?: new)? alarm$|" +
            "^(?:when|what time)(?:'s| is| are| does) (?:my |the )?(?:next )?alarms?(?: set)?(?: for| go off| ring)?$|" +
            "^(?:what|which|do i have any|do i have an|have i got any|have i got an|are there any|any|is my|is there an) alarms?" +
            "(?: (?:do i have|have i got|are))?(?: (?:set|on))?(?: for (?:today|tomorrow))?$",
    )

    /** "Wake me up on monday at 7" is in the morning, whatever time it is now; at 3, in the afternoon. */
    private val morningHours = 4..11
    private val relativeAlarm = Regex("^.*\\bin (.+)$")
    private val morning = Regex("\\b(?:in the morning|tomorrow morning|this morning|morning)\\b")
    private val evening = Regex("\\b(?:in the evening|this evening|tonight|in the afternoon|this afternoon|at night|evening|afternoon)\\b")
    private val alarmFillers = setOf(
        "set", "an", "a", "the", "my", "new", "alarm", "for", "at", "to", "wake", "me", "up", "get", "tomorrow",
        "today", "called", "named", "labeled", "labelled", "label", "on", "create", "make", "add", "please", "and", "repeat", "repeating",
    )

    private fun alarm(said: String, now: LocalDateTime): Command? {
        if (showAlarms.matches(said)) return Command.ShowAlarms
        if (!alarmWord.containsMatchIn(said)) return null
        val on = AlarmDays.find(said, now.toLocalDate())
        val text = on?.rest ?: said

        // "wake me up in 8 hours", "alarm in 20 minutes"
        relativeAlarm.matchEntire(text)?.let { m ->
            Spoken.duration(m.groupValues[1])?.let { seconds ->
                val at = now.plusSeconds(seconds.toLong())
                return Command.SetAlarm(at.hour, at.minute)
            }
        }

        val meridiemHint = when {
            morning.containsMatchIn(text) -> Spoken.Meridiem.AM
            evening.containsMatchIn(text) -> Spoken.Meridiem.PM
            else -> null
        }
        val stripped = text.replace(morning, " ").replace(evening, " ").replace(Words.spaces, " ").trim()
        val words = words(stripped)
        for (length in minOf(words.size, 5) downTo 1) {
            for (start in 0..words.size - length) {
                val time = Spoken.clock(words.subList(start, start + length).joinToString(" ")) ?: continue
                val rest = words.subList(0, start) + words.subList(start + length, words.size)
                // Leftover non-filler words are the label: "alarm 6am gym".
                val label = leftover(rest, alarmFillers)
                val withHint = if (time.meridiem == null && meridiemHint != null && time.hour in 1..12) {
                    time.copy(meridiem = meridiemHint)
                } else if (time.meridiem == null && on != null && time.hour in 1..12) {
                    time.copy(meridiem = if (time.hour in morningHours) Spoken.Meridiem.AM else Spoken.Meridiem.PM)
                } else {
                    time
                }
                val resolved = withHint.resolve(now.toLocalTime())
                val once = Command.SetAlarm(resolved.hour, resolved.minute, label)
                // Clock apps set an alarm for a day by repeating it every week, so only when it wouldn't ring then anyway.
                return if (on == null || !on.repeats && once.next(now).dayOfWeek in on.days) once else once.copy(days = on.days, once = !on.repeats)
            }
        }
        return null
    }

    private val alarmControl = Regex(
        "^(stop|dismiss|silence|shut off|shut up|turn off|switch off|cancel|delete|remove|disable|skip|clear|get rid of)" +
            "(?: (.*?))? alarms?(?: clock)?(?: (?:for|at|set for) (.+))?$",
    )
    private val ringingVerbs = setOf("stop", "dismiss", "silence", "shut off", "shut up", "turn off", "switch off")
    private val alarmDeterminers = setOf(
        "the", "my", "this", "that", "a", "an", "of", "set", "for", "at", "tomorrow", "tomorrow's", "tonight", "tonight's", "today",
        "today's", "morning", "ringing", "current", "wake", "up",
    )
    private val snooze = Regex("^snooze(?: (?:the|my|this|that|it))?(?: alarm)?(?: (?:for |by )?(.+))?$")
    private val moreMinutes = Regex("^(?:give me |just )?(\\S+(?: \\S+)? more minutes?|another \\S+ minutes?)$")
    private val stopTimer = Regex(
        "^(?:stop|dismiss|silence|cancel|turn off|switch off|end|shut off|kill|delete|remove|clear)" +
            "(?: the| my| this| that| all| all the| all my| all of my)? (?:timers?|countdowns?)(?: that's ringing| ringing)?$",
    )

    /** "cancel my 7am alarm", "stop the alarm", "snooze for 5 minutes", "stop the timer". */
    private fun clockControls(text: String): Command? {
        if (stopTimer.matches(text)) return Command.StopTimer
        (moreMinutes.matchEntire(text) ?: snooze.matchEntire(text))?.let { m ->
            val rest = m.groupValues[1].replace(" more ", " ").removePrefix("another ")
            if (rest.isEmpty()) return Command.SnoozeAlarm()
            val seconds = Spoken.duration(rest, bareNumberUnit = 60) ?: return null
            return Command.SnoozeAlarm((seconds / 60).coerceIn(1, MAX_SNOOZE_MINUTES))
        }
        val m = alarmControl.matchEntire(text) ?: return null
        val verb = m.groupValues[1]
        val words = words("${m.groupValues[2]} ${m.groupValues[3]}")
        val meridiem = when {
            morning.containsMatchIn(text) -> Spoken.Meridiem.AM
            evening.containsMatchIn(text) -> Spoken.Meridiem.PM
            else -> null
        }
        val rest = words.filter { it !in alarmDeterminers && it !in setOf("in", "evening", "afternoon", "night", "tonight") }
        val target = when {
            "all" in rest || "every" in rest -> AlarmTarget.All
            "next" in rest || "upcoming" in rest -> AlarmTarget.Next
            rest.isEmpty() -> if (verb in ringingVerbs) AlarmTarget.Ringing else AlarmTarget.Next
            else -> {
                val time = Spoken.clock(rest.joinToString(" "))
                    ?: AlarmDays.find(rest.joinToString(" "), LocalDate.MIN.plusYears(1))?.let { Spoken.clock(it.rest) }
                when {
                    time == null -> AlarmTarget.Labeled(rest.joinToString(" "))
                    time.meridiem == null && meridiem != null && time.hour in 1..12 -> {
                        val hour = if (meridiem == Spoken.Meridiem.PM) time.hour % 12 + 12 else time.hour % 12
                        AlarmTarget.At(hour, time.minute, meridiem == Spoken.Meridiem.PM)
                    }
                    time.meridiem == null -> AlarmTarget.At(time.hour, time.minute, null)
                    else -> {
                        val pm = time.meridiem == Spoken.Meridiem.PM
                        AlarmTarget.At(if (pm) time.hour % 12 + 12 else time.hour % 12, time.minute, pm)
                    }
                }
            }
        }
        return Command.DismissAlarm(target)
    }

    private const val MAX_TIMER_SECONDS = 24 * 3600
    private const val MAX_SNOOZE_MINUTES = 60
}
