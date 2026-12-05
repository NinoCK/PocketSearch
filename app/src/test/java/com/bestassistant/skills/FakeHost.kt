package com.bestassistant.skills

import android.content.Context
import com.bestassistant.calendar.CalendarStore
import com.bestassistant.commands.Command
import com.bestassistant.commands.match.RoutineTrigger
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.integration.Integration
import com.bestassistant.integration.MusicService
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.media.MediaControl
import com.bestassistant.parking.Parking
import com.bestassistant.phone.CallHistory
import com.bestassistant.reminders.Reminders
import com.bestassistant.run.InfoReplies
import com.bestassistant.skills.device.Torch
import com.bestassistant.weather.DeviceLocation
import com.fastsearch.data.AppSettings

/**
 * A [SkillHost] with the app's real words, requests understood as with Home Assistant installed,
 * the default settings, and [lookups], [integrations] and [routines] when a test gives them; anything
 * on the phone a skill reaches for (its context, the torch, the media session, the location...) fails the test.
 */
open class FakeHost(
    override val texts: Texts = StringsXml(),
    private val lookups: InfoReplies.Sources? = null,
    override val integrations: List<Integration> = emptyList(),
    override val routines: List<RoutineTrigger> = emptyList(),
) : SkillHost {
    private val router = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests)))

    override fun phoneClock(hour: Int, minute: Int): String = texts.clock(hour, minute)
    override val sources: InfoReplies.Sources get() = lookups ?: unused()
    override fun parse(text: String): Command? = router.parse(text)
    override var lastSaid: String? = null
    override val calendar: CalendarStore get() = unused()
    override val calls: CallHistory get() = unused()
    override val app: Context get() = unused()
    override val settings: AppSettings get() = AppSettings()
    override val torch: Torch get() = unused()
    override val media: MediaControl get() = unused()
    override val location: DeviceLocation get() = unused()
    override val parking: Parking get() = unused()
    override val reminders: Reminders get() = unused()
    override fun music(packageName: String): MusicService? = null

    private fun unused(): Nothing = error("Not used by this test")
}
