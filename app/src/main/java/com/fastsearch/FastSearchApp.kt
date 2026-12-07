package com.fastsearch

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.bestassistant.calendar.CalendarStore
import com.bestassistant.commands.Command
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.device.Answers
import com.bestassistant.device.CommandRunner
import com.bestassistant.integrations.AppIntegrationHost
import com.bestassistant.integrations.Integrations
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.jellyfin.JellyfinIntegration
import com.bestassistant.integrations.spotify.SpotifyIntegration
import com.bestassistant.integrations.tasker.TaskerIntegration
import com.bestassistant.language.AppLanguage
import com.bestassistant.media.MediaControl
import com.bestassistant.money.ExchangeRates
import com.bestassistant.parking.Parking
import com.bestassistant.phone.CallHistory
import com.bestassistant.reminders.Reminders
import com.bestassistant.routines.RoutineRunner
import com.bestassistant.routines.Routines
import com.bestassistant.run.CommandExecutor
import com.bestassistant.run.InfoReplies
import com.bestassistant.skills.AppSkillHost
import com.bestassistant.skills.ResourceTexts
import com.bestassistant.skills.SkillRegistry
import com.bestassistant.skills.Texts
import com.bestassistant.skills.builtInSkills
import com.bestassistant.skills.device.Torch
import com.bestassistant.skills.plan
import com.bestassistant.skills.reply
import com.bestassistant.speech.Responder
import com.bestassistant.speech.Speaker
import com.bestassistant.wake.WakeModel
import com.bestassistant.wiki.WikipediaClient
import com.bestassistant.wiki.WiktionaryClient
import com.bestassistant.weather.DeviceLocation
import com.bestassistant.weather.WeatherClient
import com.fastsearch.data.AppPreferences
import com.fastsearch.data.AppRepository
import com.fastsearch.data.ContactRepository
import com.fastsearch.data.DuckDuckGoClient
import com.fastsearch.data.LauncherStateRepository
import com.fastsearch.data.UsageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow

class FastSearchApp : Application() {

    /** Lives as long as the process; used for work that must outlive a single overlay session. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var preferences: AppPreferences
        private set
    lateinit var usage: UsageStore
        private set
    lateinit var apps: AppRepository
        private set

    /** What PocketLauncher shares, so the app results match its drawer: hidden apps, names and shortcuts. */
    lateinit var launcher: LauncherStateRepository
        private set
    lateinit var contacts: ContactRepository
        private set
    val web = DuckDuckGoClient()
    val weather = WeatherClient()
    val wikipedia = WikipediaClient()
    val wiktionary = WiktionaryClient()
    lateinit var speaker: Speaker
        private set
    lateinit var responder: Responder
        private set
    lateinit var location: DeviceLocation
        private set
    lateinit var commands: CommandRunner
        private set
    /** The back camera's flash, which the flashlight skill switches and the results show. */
    lateinit var torch: Torch
        private set
    lateinit var media: MediaControl
        private set
    lateinit var wakeModel: WakeModel
        private set
    /** Tasker, Home Assistant, Spotify: each a module of its own, installed (or not) from settings. */
    lateinit var integrations: Integrations
        private set
    lateinit var reminders: Reminders
        private set
    lateinit var parking: Parking
        private set
    lateinit var calendar: CalendarStore
        private set
    lateinit var calls: CallHistory
        private set
    lateinit var exchangeRates: ExchangeRates
        private set

    /** "Good morning" and the like: the user's routines, and what runs them. */
    lateinit var routines: Routines
        private set
    val routineRunner by lazy { RoutineRunner(this, parse) }

    /**
     * What requests mean, with the [integrations] and [routines] installed now: built in [onCreate]
     * from what is installed, so the very first request already knows them, and again when they change.
     */
    lateinit var router: StateFlow<CommandRouter>
        private set

    /** What a request asks for, for what reads requests outside the search screen (routines, their permissions). */
    val parse: (String) -> Command? = { router.value.parse(it) }

    /** The words replies and cards are made of, in the assistant's language. */
    val texts: Texts by lazy { ResourceTexts { localized } }

    /** Every capability of the assistant, each in one place: which one serves a command, and how. */
    val skills by lazy { SkillRegistry(builtInSkills(AppSkillHost(this))) }

    /** Where information requests are looked up on the spot (for routines). */
    val answers by lazy { Answers(this) }

    /** What's said for an information request, read from its card on screen or looked up now. */
    val infoReplies by lazy { InfoReplies(skills) }

    /** Runs what a command comes to, the same way for the overlay and for routines. */
    val executor by lazy {
        CommandExecutor(
            plan = { command, contact -> skills.plan(command, contact) },
            reply = { command, contact -> skills.reply(command, contact) },
            scope = appScope,
            noApp = { localized.getString(R.string.error_no_app) },
        )
    }

    /** This app's resources in the assistant's language, for replies spoken after the overlay closes. */
    lateinit var localized: Context
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        applyLanguage()
        usage = UsageStore(this)
        contacts = ContactRepository(this)
        location = DeviceLocation(this)
        media = MediaControl(this)
        val host = AppIntegrationHost(this, { localized }, appScope, understands = { router.value.parse(it) != null })
        // Their requests are matched in Integrations.ORDER, whatever the order here.
        integrations = Integrations(
            this, host,
            listOf(TaskerIntegration(host), JellyfinIntegration(host), HomeAssistantIntegration(host), SpotifyIntegration(host)),
        )
        reminders = Reminders(this)
        parking = Parking(this)
        calendar = CalendarStore(this)
        calls = CallHistory(this)
        exchangeRates = ExchangeRates(this)
        routines = Routines(this)
        router = installedRouters(integrations.installed, routines.all, appScope)
        commands = CommandRunner(integrations)
        torch = Torch(this)
        speaker = Speaker(this, preferences)
        responder = Responder { localized }
        wakeModel = WakeModel(this, appScope)
        launcher = LauncherStateRepository(this, appScope)
        apps = AppRepository(this, appScope, preferences.settings, launcher.state)
        // Index apps right away so the first assistant invocation already has results.
        apps.refresh()
    }

    /** Applies English to formatting and resources. */
    fun applyLanguage() {
        AppLanguage.apply()
        localized = AppLanguage.wrap(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Android resets the default locale here; the phone's region may also have changed.
        applyLanguage()
        // Dark mode or new wallpaper colours: themed icons take the theme's colours.
        apps.restyle()
    }
}

val Context.fastSearch: FastSearchApp get() = applicationContext as FastSearchApp
