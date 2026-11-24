package com.bestassistant.skills

import com.bestassistant.device.TimeText
import com.fastsearch.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** "Friday, 25 December", with the year when it isn't this one. */
fun Texts.longDate(date: LocalDate, today: LocalDate = LocalDate.now()): String =
    date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy", locale))

/** "25 December", with the year when it isn't this one. */
fun Texts.shortDate(date: LocalDate, today: LocalDate = LocalDate.now()): String =
    date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy", locale))

/** For reading aloud: "5 minutes", "1 hour and 30 minutes", "45 seconds". */
fun Texts.spokenDuration(totalSeconds: Int): String = TimeText.spokenDuration(
    totalSeconds,
    and = get(R.string.say_and),
    hours = { plural(R.plurals.spoken_hours, it, it) },
    minutes = { plural(R.plurals.spoken_minutes, it, it) },
    seconds = { plural(R.plurals.spoken_seconds, it, it) },
)
