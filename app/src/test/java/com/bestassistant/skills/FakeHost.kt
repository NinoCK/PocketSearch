package com.bestassistant.skills

import com.bestassistant.device.CommandRunner
import com.bestassistant.speech.Responder
import com.bestassistant.weather.DeviceLocation
import com.bestassistant.weather.WeatherClient

/** A [SkillHost] with the app's real words and nothing else: a test overrides what its skill uses. */
open class FakeHost(override val texts: Texts = StringsXml()) : SkillHost {
    override val weather: WeatherClient get() = unused()
    override val location: DeviceLocation get() = unused()
    override val imperial: Boolean get() = false
    override val commands: CommandRunner get() = unused()
    override val responder: Responder get() = unused()

    private fun unused(): Nothing = error("Not used by this test")
}
