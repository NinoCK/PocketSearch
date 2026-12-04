package com.bestassistant.commands.match

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

/**
 * The days an alarm is for, in what was said: "every day", "on weekdays", "monday to thursday",
 * "every monday and wednesday", "tomorrow". [repeats] when it's for every such day rather than the
 * next one; [rest] is the request without them.
 */
internal class AlarmDays private constructor(val days: Set<DayOfWeek>, val repeats: Boolean, val rest: String) {

    companion object {
        private val names = DayOfWeek.entries.associateBy { it.name.lowercase(Locale.ROOT) }
        private val aDay = names.keys.joinToString("|", "(?:", ")")
        private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

        /** "every morning at 7" is every day, in the morning; "monday night" is in the evening. */
        private val everyPart = Regex("\\b(?:every|each) (morning|afternoon|evening)\\b")
        private val everyNight = Regex("\\b(?:every|each) night\\b")
        private val dayNight = Regex("\\b(tomorrow|$aDay) night\\b")

        private val everyDay = Regex("\\b(?:every ?day|every single day|each day|daily)\\b")
        private val weekdays = Regex("\\b(?:(?:on|every|each|during) )?(?:the )?(?:week ?days?|work ?days?|working days?)\\b")
        private val weekends = Regex("\\b(?:(?:on|every|each|at|this) )?(?:the )?weekends?\\b")
        private val range = Regex("\\b(?:(?:from|every|on) )?($aDay)s? (?:to|through|thru|until|till) ($aDay)s?\\b")
        private val tomorrow = Regex("\\b((?:the )?day after )?tomorrow\\b")
        private val one = Regex("\\b((?:every|each) )?(?:(?:on|this|next|coming) )*($aDay)(s)?\\b")
        private val label = Regex(" (?:called|named|labell?ed) ")
        private val everyLeft = Regex("\\b(?:every|each)\\b(?= and|, )")

        /** The days in [text], said on [today]; null when it names none. */
        fun find(text: String, today: LocalDate): AlarmDays? {
            // "called sunday roast" is its name.
            val named = label.find(text)?.range?.first ?: text.length
            var rest = text.substring(0, named).replace(everyPart, "every day in the $1").replace(everyNight, "every day in the evening")
                .replace(dayNight, "$1 in the evening")
            val days = sortedSetOf<DayOfWeek>()
            var repeats = false

            fun take(pattern: Regex, found: (MatchResult) -> Collection<DayOfWeek>) {
                rest = rest.replace(pattern) {
                    days += found(it)
                    " "
                }
            }
            take(everyDay) { DayOfWeek.entries }
            take(weekdays) { DayOfWeek.entries - weekend }
            take(weekends) { weekend }
            take(range) { m -> between(names.getValue(m.groupValues[1]), names.getValue(m.groupValues[2])) }
            take(tomorrow) { m -> listOf(today.plusDays(if (m.groupValues[1].isEmpty()) 1 else 2).dayOfWeek) }
            take(one) { m ->
                if (m.groupValues[1].isNotEmpty() || m.groupValues[3].isNotEmpty()) repeats = true
                listOf(names.getValue(m.groupValues[2]))
            }
            if (days.isEmpty()) return null
            rest = (rest.replace(everyLeft, " ") + text.substring(named)).replace(Words.spaces, " ").trim()
            return AlarmDays(days, repeats || days.size > 1, rest)
        }

        /** [first] to [last], over the weekend when it comes to that: "friday to monday". */
        private fun between(first: DayOfWeek, last: DayOfWeek): List<DayOfWeek> =
            generateSequence(first) { it.plus(1).takeIf { _ -> it != last } }.take(DayOfWeek.entries.size).toList()
    }
}
