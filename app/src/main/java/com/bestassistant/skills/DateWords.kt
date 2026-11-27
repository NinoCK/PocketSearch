package com.bestassistant.skills

import com.bestassistant.device.TimeText
import com.fastsearch.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** "Friday, 25 December", with the year when it isn't this one. */
fun Texts.longDate(date: LocalDate, today: LocalDate = LocalDate.now()): String =
    date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy", locale))

/** "25 December", with the year when it isn't this one. */
fun Texts.shortDate(date: LocalDate, today: LocalDate = LocalDate.now()): String =
    date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy", locale))

/** "today at 15:00", "yesterday at 9:12", "on Monday at 10:00", "on 3 March at 10:00". */
fun Texts.moment(at: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String {
    val clock = clock(at.hour, at.minute)
    val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
    return when {
        days == 0L -> get(R.string.moment_today, clock)
        days == 1L -> get(R.string.moment_tomorrow, clock)
        days == -1L -> get(R.string.moment_yesterday, clock)
        days in -6..6 -> get(R.string.moment_day, at.dayOfWeek.getDisplayName(TextStyle.FULL, locale), clock)
        else -> get(R.string.moment_date, shortDate(at.toLocalDate(), now.toLocalDate()), clock)
    }
}

/** For reading aloud: "5 minutes", "1 hour and 30 minutes", "45 seconds". */
fun Texts.spokenDuration(totalSeconds: Int): String = TimeText.spokenDuration(
    totalSeconds,
    and = get(R.string.say_and),
    hours = { plural(R.plurals.spoken_hours, it, it) },
    minutes = { plural(R.plurals.spoken_minutes, it, it) },
    seconds = { plural(R.plurals.spoken_seconds, it, it) },
)

/** For showing: "5 min", "1 h 30 min", "45 s". */
fun Texts.duration(totalSeconds: Int): String = TimeText.duration(
    totalSeconds,
    hours = { get(R.string.duration_h, it) },
    minutes = { get(R.string.duration_min, it) },
    seconds = { get(R.string.duration_s, it) },
)
