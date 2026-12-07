package com.fastsearch.assist

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.Command
import com.bestassistant.commands.WeatherDay
import com.bestassistant.phone.PhoneCall
import com.bestassistant.skills.calendar.AgendaSkill
import com.bestassistant.skills.calendar.NextEventSkill
import com.bestassistant.skills.calls.MissedCallsSkill
import com.bestassistant.skills.facts.CurrencySkill
import com.bestassistant.skills.facts.factSkill
import com.bestassistant.skills.isConfident
import com.bestassistant.skills.isInformation
import com.bestassistant.skills.isSelfContained
import com.bestassistant.skills.knowledge.DefineSkill
import com.bestassistant.skills.knowledge.LookupSkill
import com.bestassistant.skills.needsContact
import com.bestassistant.skills.weather.WeatherSkill
import com.bestassistant.weather.Forecast
import com.bestassistant.wiki.Article
import com.bestassistant.wiki.Definition
import com.fastsearch.FastSearchApp
import com.fastsearch.data.AppEntry
import com.fastsearch.data.AppSettings
import com.fastsearch.data.Contact
import com.fastsearch.data.InstantAnswer
import com.fastsearch.data.SearchEngine
import com.fastsearch.search.Calculator
import com.fastsearch.search.FuzzyMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import java.time.LocalDate

/** What pressing the keyboard's action key does, highlighted in the results. */
sealed interface TopHit {
    data class Calculation(val result: Calculator.Result) : TopHit
    data class Url(val url: String) : TopHit
    data class App(val entry: AppEntry) : TopHit
    data class ContactHit(val contact: Contact) : TopHit
    data class Web(val query: String) : TopHit

    /** An assistant command that runs on its own (alarm, timer, torch, music...). */
    data class Run(val command: Command) : TopHit

    /** "call mom" / "text alex": a command resolved to a contact. */
    data class Reach(val command: Command, val contact: Contact) : TopHit

    /** An answer on screen (weather, Wikipedia, world clock, conversion) that Enter reads out. */
    data class Info(val command: Command) : TopHit
}

/** The weather card for a weather command. */
@Immutable
sealed interface WeatherUi {
    val day: WeatherDay

    data class Loading(val place: String?, override val day: WeatherDay) : WeatherUi
    data class Ready(val forecast: Forecast, override val day: WeatherDay) : WeatherUi
    data class NeedsLocation(override val day: WeatherDay) : WeatherUi
    data class NotFound(val place: String, override val day: WeatherDay) : WeatherUi
    data class Unavailable(override val day: WeatherDay) : WeatherUi

    /** Permission is granted but the device has no recent fix (location off, or never located). */
    data class NoFix(override val day: WeatherDay) : WeatherUi
}

/** The Wikipedia card for a "what is ..." question. */
@Immutable
sealed interface WikiUi {
    data class Loading(val topic: String) : WikiUi
    data class Ready(val article: Article) : WikiUi
    data class NotFound(val topic: String) : WikiUi
    data object Unavailable : WikiUi

    val isSettled: Boolean get() = this !is Loading
}

/** "100 dollars in euros", with the ECB's rates. */
@Immutable
sealed interface CurrencyUi {
    data class Loading(val command: Command.Currency) : CurrencyUi
    data class Ready(val command: Command.Currency, val result: Double, val ratesDate: LocalDate) : CurrencyUi

    /** The ECB doesn't publish a rate for one of them (any more). */
    data class Unsupported(val command: Command.Currency) : CurrencyUi
    data object Unavailable : CurrencyUi
}

/** "define serendipity", from Wiktionary. */
@Immutable
sealed interface DefinitionUi {
    data class Loading(val word: String) : DefinitionUi
    data class Ready(val definition: Definition) : DefinitionUi
    data class NotFound(val word: String) : DefinitionUi
    data object Unavailable : DefinitionUi
}

/** "what's on my calendar today", "what's my next meeting". */
@Immutable
sealed interface AgendaUi {
    data object NeedsAccess : AgendaUi

    /** [events] for [command]: the day's, or the next one alone. */
    data class Ready(val command: Command, val events: List<CalendarEvent>) : AgendaUi
}

/** "who called me". */
@Immutable
sealed interface CallsUi {
    data object NeedsAccess : CallsUi
    data class Ready(val missed: List<PhoneCall>, val last: PhoneCall?) : CallsUi
}

/** An answer of one line that's looked up: "what time is sunset", "where am i". */
@Immutable
sealed interface FactUi {
    val command: Command

    data class Loading(override val command: Command) : FactUi

    /** [value] under its [caption]; [spoken] is the same as a sentence. */
    data class Ready(
        override val command: Command,
        val caption: String,
        val value: String,
        val spoken: String,
        val footnote: String? = null,
        /** False when precise location, which would have made it better, wasn't allowed. */
        val precise: Boolean = true,
    ) : FactUi
    data class Failed(override val command: Command, val message: String) : FactUi
    data class NeedsLocation(override val command: Command) : FactUi
}

@Immutable
data class SearchUiState(
    val query: String = "",
    val suggestedApps: List<AppEntry> = emptyList(),
    val apps: List<AppEntry> = emptyList(),
    val contacts: List<Contact> = emptyList(),
    val calculation: Calculator.Result? = null,
    val url: String? = null,
    val answer: InstantAnswer? = null,
    val webSuggestions: List<String> = emptyList(),
    val engine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val showContactsPrompt: Boolean = false,
    val command: Command? = null,
    /** The contact a call/message command resolved to. */
    val commandContact: Contact? = null,
    val weather: WeatherUi? = null,
    val wiki: WikiUi? = null,
    val currency: CurrencyUi? = null,
    val definition: DefinitionUi? = null,
    val agenda: AgendaUi? = null,
    val calls: CallsUi? = null,
    val fact: FactUi? = null,
    val showExamples: Boolean = false,
    val topHit: TopHit? = null,
)

/** A query as typed, and the [command] it asks for (null for a plain search). */
internal data class ParsedQuery(val query: String, val command: Command?)

/**
 * Parses each new query once, on [Dispatchers.Default], so every result and card on the search
 * screen reads the same [ParsedQuery]. A query and its command always travel together: a slow
 * parse of an older query can't be paired with a newer one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun parsedQueries(queries: Flow<String>, parse: (String) -> Command?): Flow<ParsedQuery> =
    queries.distinctUntilChanged().mapLatest { ParsedQuery(it, parse(it)) }.flowOn(Dispatchers.Default)

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(private val app: FastSearchApp) : ViewModel() {

    private val query = MutableStateFlow("")
    private val contactsPermission = MutableStateFlow(app.contacts.hasPermission())
    private val locationPermission = MutableStateFlow(app.location.hasPermission())
    private val preciseLocationPermission = MutableStateFlow(app.location.hasPrecisePermission())
    private val calendarPermission = MutableStateFlow(app.calendar.canRead())
    private val callLogPermission = MutableStateFlow(app.calls.canRead())
    private val settings = app.preferences.settings
    private val skills = app.skills

    /** What the query asks for, worked out once for everything below. */
    private val parsed: StateFlow<ParsedQuery> = parsedQueries(query) { app.router.value.parse(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ParsedQuery("", null))

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun refreshPermissions() {
        contactsPermission.value = app.contacts.hasPermission()
        locationPermission.value = app.location.hasPermission()
        preciseLocationPermission.value = app.location.hasPrecisePermission()
        calendarPermission.value = app.calendar.canRead()
        callLogPermission.value = app.calls.canRead()
        if (app.apps.apps.value.isEmpty()) app.apps.refresh()
    }

    fun recordLaunch(entry: AppEntry) {
        app.usage.recordLaunch(entry.key, FuzzyMatcher.normalize(appQuery(parsed.value)).replace(" ", ""))
    }

    /** A question PocketSearch asked back, waiting for its answer: kept here so it outlives the overlay being recreated. */
    val question = MutableStateFlow<AskedQuestion?>(null)

    private data class Local(
        val query: String,
        val apps: List<AppEntry> = emptyList(),
        val suggested: List<AppEntry> = emptyList(),
        val bestAppScore: Int = 0,
        val calculation: Calculator.Result? = null,
        val url: String? = null,
        val command: Command? = null,
    )

    private val local = combine(parsed, app.apps.apps, app.apps.shortcuts, settings) { p, apps, shortcuts, s -> LocalInput(p, apps, shortcuts, s) }
        .mapLatest { computeLocal(it.parsed, it.apps, it.shortcuts, it.settings) }
        .flowOn(Dispatchers.Default)

    private data class LocalInput(val parsed: ParsedQuery, val apps: List<AppEntry>, val shortcuts: List<AppEntry>, val settings: AppSettings)

    private val contacts = combine(parsed, contactsPermission, settings.map { it.searchContacts }.distinctUntilChanged()) { p, granted, enabled ->
        Triple(contactQuery(p), granted, enabled)
    }.transformLatest { (q, granted, enabled) ->
        if (q.isEmpty() || !granted || !enabled) emit(emptyList()) else emit(app.contacts.search(q))
    }

    private val suggestions = combine(parsed, settings.map { it.webSuggestions }.distinctUntilChanged()) { p, enabled ->
        Triple(p.query.trim(), p.command, enabled)
    }.transformLatest { (q, command, enabled) ->
        if (q.isEmpty() || !enabled || Calculator.evaluate(q) != null || command?.isConfident(skills) == true) {
            emit(emptyList())
        } else {
            delay(90) // coalesce fast typing
            emit(app.web.suggestions(q))
        }
    }

    private val answer = combine(parsed, settings.map { it.instantAnswers }.distinctUntilChanged()) { p, enabled ->
        Triple(p.query.trim(), p.command, enabled)
    }.transformLatest { (q, command, enabled) ->
        emit(null)
        if (enabled && q.length >= 3 && Calculator.evaluate(q) == null && command == null) {
            delay(450) // only ask once the user pauses
            emit(app.web.instantAnswer(q))
        }
    }

    private data class WeatherRequest(val command: Command.Weather?, val enabled: Boolean, val imperial: Boolean, val located: Boolean)

    private val weather = combine(
        parsed.map { it.command as? Command.Weather }.distinctUntilChanged(),
        settings.map { it.weather to it.units.isImperial() }.distinctUntilChanged(),
        locationPermission,
    ) { command, (enabled, imperial), located -> WeatherRequest(command, enabled, imperial, located) }
        .transformLatest { request ->
            val command = request.command
            if (command == null || !request.enabled) {
                emit(null)
                return@transformLatest
            }
            if (command.place == null && !request.located) {
                emit(WeatherUi.NeedsLocation(command.day))
                return@transformLatest
            }
            emit(WeatherUi.Loading(command.place, command.day))
            if (command.place != null) delay(350) // don't geocode every keystroke of "weather in lon..."
            emit(skills.get<WeatherSkill>().load(command, request.imperial, request.located))
        }

    private val wiki = combine(
        parsed.map { it.command as? Command.Lookup }.distinctUntilChanged(),
        settings.map { it.wikipedia }.distinctUntilChanged(),
    ) { command, enabled -> command.takeIf { enabled } }
        .transformLatest { command ->
            if (command == null) {
                emit(null)
                return@transformLatest
            }
            emit(WikiUi.Loading(command.topic))
            delay(400) // wait for the user to finish the question
            emit(skills.get<LookupSkill>().load(command))
        }

    private val currency = parsed.map { it.command as? Command.Currency }.distinctUntilChanged().transformLatest { command ->
        if (command == null) {
            emit(null)
            return@transformLatest
        }
        emit(CurrencyUi.Loading(command))
        delay(250) // the amount may still be being typed
        emit(skills.get<CurrencySkill>().load(command))
    }

    private val definition = parsed.map { it.command as? Command.Define }.distinctUntilChanged().transformLatest { command ->
        if (command == null) {
            emit(null)
            return@transformLatest
        }
        emit(DefinitionUi.Loading(command.word))
        delay(400) // wait for the user to finish the word
        emit(skills.get<DefineSkill>().load(command))
    }

    private val agenda = combine(
        parsed.map { p -> p.command.takeIf { it is Command.Agenda || it == Command.NextEvent } }.distinctUntilChanged(),
        calendarPermission,
    ) { command, granted -> command to granted }.transformLatest { (command, granted) ->
        when (command) {
            null -> emit(null)
            is Command.Agenda -> emit(skills.get<AgendaSkill>().load(command, granted))
            else -> emit(skills.get<NextEventSkill>().load(granted))
        }
    }

    private val calls = combine(parsed.map { it.command == Command.MissedCalls }.distinctUntilChanged(), callLogPermission) { asked, granted ->
        asked to granted
    }.transformLatest { (asked, granted) ->
        if (!asked) emit(null) else emit(skills.get<MissedCallsSkill>().load(granted))
    }

    private val fact = combine(
        parsed.map { p -> p.command?.takeIf { skills.factSkill(it) != null } }.distinctUntilChanged(),
        settings.map { it.weather }.distinctUntilChanged(),
        locationPermission,
        preciseLocationPermission, // looked up again once it's allowed
    ) { command, weather, located, _ ->
        // Sunrise and sunset come from the weather service: not when that's turned off.
        command.takeIf { weather || it !is Command.Sun } to located
    }.transformLatest { (command, located) ->
        if (command == null) {
            emit(null)
            return@transformLatest
        }
        emit(FactUi.Loading(command))
        delay(400) // the question may still be being typed
        skills.factSkill(command)?.let { emit(it.load(command, located)) }
    }

    private data class Cards(
        val currency: CurrencyUi?,
        val definition: DefinitionUi?,
        val agenda: AgendaUi?,
        val calls: CallsUi?,
        val fact: FactUi?,
    )

    val uiState: StateFlow<SearchUiState> = combine(
        local,
        contacts,
        suggestions,
        answer,
        combine(settings, weather, wiki, combine(currency, definition, agenda, calls, fact, ::Cards)) { s, w, k, cards -> Extras(s, w, k, cards) },
    ) { l, c, s, a, extras ->
        val st = extras.settings
        val normalizedQuery = l.query.lowercase()
        // Autocomplete for a maths expression is noise; the inline answer already covers it.
        val webSuggestions = if (l.calculation != null) {
            emptyList()
        } else {
            s.filter { it.lowercase() != normalizedQuery }.take(MAX_SUGGESTIONS)
        }
        val command = l.command
        val commandContact = if (command?.needsContact(skills) == true) c.firstOrNull { it.number != null } else null
        SearchUiState(
            query = l.query,
            suggestedApps = l.suggested,
            apps = l.apps,
            contacts = c,
            calculation = l.calculation,
            url = l.url,
            // When the query clearly names an app ("sett" -> Settings), a Wikipedia card is noise.
            answer = a.takeIf { l.bestAppScore < FuzzyMatcher.WORD_PREFIX - 20 },
            webSuggestions = webSuggestions,
            engine = st.engine,
            // "timer 5 min" isn't looking for a person; "call mom" is.
            showContactsPrompt = st.searchContacts && !contactsPermission.value && l.query.length >= 2 &&
                command?.isConfident(skills) != true,
            command = command,
            commandContact = commandContact,
            weather = extras.weather,
            wiki = extras.wiki,
            currency = extras.cards.currency,
            definition = extras.cards.definition,
            agenda = extras.cards.agenda,
            calls = extras.cards.calls,
            fact = extras.cards.fact,
            showExamples = l.query.isEmpty() && st.commandHints,
            topHit = topHit(l, c, commandContact),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SearchUiState())

    private data class Extras(val settings: AppSettings, val weather: WeatherUi?, val wiki: WikiUi?, val cards: Cards)

    /**
     * The local results for [parsed]: the apps, and for a plain query (not a command such as "open …") PocketLauncher's
     * [shortcuts] of them too, ranked together.
     */
    private fun computeLocal(parsed: ParsedQuery, apps: List<AppEntry>, shortcuts: List<AppEntry>, settings: AppSettings): Local {
        val q = parsed.query.trim()
        if (q.isEmpty()) {
            val suggested = if (settings.suggestedApps) app.apps.suggestions(apps, app.usage, SUGGESTED_APPS) else emptyList()
            return Local(query = q, suggested = suggested)
        }

        val command = parsed.command
        // "open spotify" ranks apps by "spotify".
        val normalized = FuzzyMatcher.normalize((command as? Command.OpenApp)?.name ?: q)
        val compact = normalized.replace(" ", "")
        val candidates = if (command == null) apps + shortcuts else apps
        val scored = candidates.mapNotNull { entry ->
            val base = FuzzyMatcher.score(normalized, entry.searchKeys)
            if (base <= 0) null else Scored(entry, base, base + app.usage.boost(entry.key, compact))
        }
        val bestBase = scored.maxOfOrNull { it.base } ?: 0
        // When there are strong matches, drop the fuzzy noise.
        val floor = if (bestBase >= FuzzyMatcher.SUBSTRING) FuzzyMatcher.TYPO - 50 else 0
        val ranked = scored
            .filter { it.base >= floor }
            .sortedWith(compareByDescending<Scored> { it.total }.thenBy { it.entry.shortcut != null }.thenBy { it.entry.label.lowercase() })
            .take(MAX_APPS)

        return Local(
            query = q,
            apps = ranked.map { it.entry },
            bestAppScore = ranked.firstOrNull()?.base ?: 0,
            calculation = Calculator.evaluate(q),
            url = detectUrl(q) ?: (command as? Command.OpenApp)?.let { detectUrl(it.name) },
            command = command,
        )
    }

    private class Scored(val entry: AppEntry, val base: Int, val total: Int)

    private fun topHit(local: Local, contacts: List<Contact>, commandContact: Contact?): TopHit? {
        if (local.query.isEmpty()) return null
        val command = local.command
        return when {
            command != null && command.isSelfContained(skills) -> TopHit.Run(command)
            command != null && commandContact != null -> TopHit.Reach(command, commandContact)
            command != null && command.isInformation(skills) -> TopHit.Info(command)
            local.calculation != null -> TopHit.Calculation(local.calculation)
            local.url != null -> TopHit.Url(local.url)
            local.apps.isNotEmpty() && local.bestAppScore >= FuzzyMatcher.TYPO -> TopHit.App(local.apps.first())
            contacts.isNotEmpty() -> TopHit.ContactHit(contacts.first())
            else -> TopHit.Web(local.query)
        }
    }

    companion object {
        private const val SUGGESTED_APPS = 10
        private const val MAX_APPS = 10
        private const val MAX_SUGGESTIONS = 5

        /** What contacts are searched for: the name in "call mom", otherwise the query. */
        private fun contactQuery(parsed: ParsedQuery): String = when (val command = parsed.command) {
            is Command.Call -> command.who
            is Command.Message -> command.who
            is Command.ShareLocation -> command.who
            else -> parsed.query.trim()
        }

        private fun appQuery(parsed: ParsedQuery): String = (parsed.command as? Command.OpenApp)?.name ?: parsed.query

        private val urlPattern = Regex(
            "^(https?://)?(localhost|([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,24})(:\\d{1,5})?(/\\S*)?$",
            RegexOption.IGNORE_CASE,
        )

        private val commonTlds = setOf(
            "com", "org", "net", "edu", "gov", "mil", "int", "io", "dev", "app", "ai", "info", "biz",
            "xyz", "me", "co", "tv", "gg", "ly", "sh", "page", "blog", "shop", "store", "tech",
            "online", "site", "news", "wiki", "cloud", "eu",
        )

        fun detectUrl(query: String): String? {
            val q = query.trim()
            if (q.contains(' ') || !urlPattern.matches(q)) return null
            val hasScheme = q.startsWith("http://", true) || q.startsWith("https://", true)
            if (hasScheme) return q
            // Without a scheme, only accept real-looking domains so "file.txt" isn't treated as a link.
            val host = q.substringBefore('/').substringBefore(':')
            val tld = host.substringAfterLast('.', "").lowercase()
            return if (tld.length == 2 || tld in commonTlds) "https://$q" else null
        }

        val Factory = viewModelFactory {
            initializer { SearchViewModel(this[APPLICATION_KEY] as FastSearchApp) }
        }
    }
}
