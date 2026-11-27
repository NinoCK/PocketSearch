package com.bestassistant.skills.reminders

import com.bestassistant.commands.Command
import com.bestassistant.commands.ReminderTime
import com.bestassistant.reminders.Reminder
import com.bestassistant.skills.MORNING
import com.bestassistant.skills.StringsXml
import com.bestassistant.skills.assertPhrases
import com.bestassistant.skills.isCancel
import com.bestassistant.skills.replyTo
import com.bestassistant.skills.unused
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class ReminderSkillsTest {

    private val reminders = ReminderSkills(StringsXml(), unused()) { MORNING }
    private val words = reminders.words
    private val today = MORNING.toLocalDate()

    @Test
    fun phrases() = assertPhrases(
        reminders.all,
        mapOf(
            "remind me at 5 to call mom" to Command.Remind("call mom", ReminderTime.At(today, 17, 0)),
            "remind me to call mom at 5" to Command.Remind("call mom", ReminderTime.At(today, 17, 0)),
            "remind me in 20 minutes to check the oven" to Command.Remind("check the oven", ReminderTime.After(1200)),
            "remind me in twenty minutes" to Command.Remind(null, ReminderTime.After(1200)),
            "remind me tomorrow to pay the rent" to Command.Remind("pay the rent", ReminderTime.At(today.plusDays(1), 9, 0)),
            "remind me to take out the trash tonight" to Command.Remind("take out the trash", ReminderTime.At(today, 20, 0)),
            "set a reminder for 7:30 pm to watch the game" to Command.Remind("watch the game", ReminderTime.At(today, 19, 30)),
            "remind me on monday at 3 to call the bank" to Command.Remind("call the bank", ReminderTime.At(today.plusDays(2), 15, 0)),
            "remind me on march 3rd to call the bank" to Command.Remind("call the bank", ReminderTime.At(LocalDate.of(2027, 3, 3), 9, 0)),
            "remind me to call mom" to Command.Remind("call mom", null),
            "remind me" to Command.Remind(null, null),
            "show my reminders" to Command.ShowReminders,
            "what are my reminders" to Command.ShowReminders,
            "cancel all my reminders" to Command.CancelReminders,
        ),
    )

    @Test
    fun repliesAreTheSteps() {
        // What reminders say depends on what was set or found: their steps say it.
        assertNull(reminders.remind.replyTo(Command.Remind("call mom", ReminderTime.After(600))))
        assertNull(reminders.showReminders.replyTo(Command.ShowReminders))
        assertNull(reminders.cancelReminders.replyTo(Command.CancelReminders))
    }

    @Test
    fun setting() {
        val at = MORNING.plusMinutes(20)
        assertEquals("Reminder set for 8:35", words.set(at))
        assertEquals(
            "Affirmative. I shall remind you in 20 minutes: check the oven.",
            words.setReply("check the oven", ReminderTime.After(1200), at, MORNING),
        )
        assertEquals("Affirmative. I shall remind you in 20 minutes.", words.setReply(null, ReminderTime.After(1200), at, MORNING))
        // "my" is read back as "your".
        assertEquals(
            "Affirmative. I shall remind you tomorrow at 9:00: pay your rent.",
            words.setReply("pay my rent", ReminderTime.At(today.plusDays(1), 9, 0), today.plusDays(1).atTime(9, 0), MORNING),
        )
    }

    @Test
    fun whenTheyGoOff() {
        assertEquals("today at 17:00", words.reminderWhen(null, today.atTime(17, 0), MORNING))
        assertEquals("tomorrow at 9:00", words.reminderWhen(null, today.plusDays(1).atTime(9, 0), MORNING))
        assertEquals("on Monday at 15:00", words.reminderWhen(null, today.plusDays(2).atTime(15, 0), MORNING))
        assertEquals("on 3 March at 9:00", words.reminderWhen(null, LocalDate.of(2027, 3, 3).atTime(9, 0), MORNING))
        assertEquals("in 1 hour and 30 minutes", words.reminderWhen(ReminderTime.After(5400), MORNING.plusMinutes(90), MORNING))
    }

    @Test
    fun listingAndCancelling() {
        fun millis(hour: Int) = today.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val (shown, said) = words.upcoming(listOf(Reminder(1, millis(17), "Call mom"), Reminder(2, millis(20), null)), MORNING)
        assertEquals("You have 2 reminders", shown)
        assertEquals("You have 2 reminders: today at 17:00, Call mom; today at 20:00.", said)
        assertEquals("You have no reminders set.", words.cancelledAll(0))
        assertEquals("Done. I have cancelled your reminder.", words.cancelledAll(1))
    }

    @Test
    fun neverMind() {
        assertTrue(isCancel("Never mind.", Locale.ENGLISH))
        assertTrue(isCancel(" cancel", Locale.ENGLISH))
        assertFalse(isCancel("at 5", Locale.ENGLISH))
    }
}
