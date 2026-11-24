# PocketSearch Architecture Refactor — Roadmap

> **For agentic workers:** this is a roadmap of seven phases, each run by its own session, **all at
> the same time** (see "Parallel execution"). A phase session implements only its own phase, task
> by task, with one commit per task. Read the whole document first; the Global Constraints apply to
> every task.

**Goal:** Make each capability live in one place, make the matching order explicit and tested, and
take execution out of `AssistActivity`, without changing what any sentence does.

**Architecture:** Today `CommandParser.parse` is a 35-step `?:` chain whose order is its meaning,
fed by global mutable state, and each command is spread over ~10 files (`Command.kt`,
`CommandParser`, `CommandRunner`, `Responder`, `SearchViewModel`, `AssistActivity`, `Answers`,
`RoutineRunner`, `AnswerCards`, `AssistantRows`). We first pin today's behaviour with a golden
corpus, then replace the chain with a `CommandRouter` over an explicit, documented list of
matchers, move step execution into a UI-agnostic `CommandExecutor`, group each capability into a
`Skill`, and finally move the pure-Kotlin core into a JVM module.

**Tech Stack:** Kotlin, Android (Compose, ViewModel, coroutines/Flow), Gradle 9.6 with version
catalog, JUnit 4. Manual dependency wiring in `FastSearchApp`.

**Spec:** the architecture review in the session that wrote this roadmap; its findings are
summarised under "Why" in each phase.

## Global Constraints

- **Behaviour is frozen.** From Phase 1 on, `GoldenCorpusTest` must pass at every commit. A
  deliberate behaviour change updates the corpus in the same commit and says so in the message.
- **Every commit compiles and passes** `gradlew testDebugUnitTest assembleDebug`.
- **One commit per task**, message in the repository's style (imperative sentence, e.g. "Parse each
  query once"), ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **No new runtime dependencies.** No DI framework; wiring stays manual in `FastSearchApp`.
- **Deterministic, rule-based, English-only, offline-first**, as today. No new network calls.
- **Keep the code's voice:** KDoc comments that say what something is for, in the style already used.
- **Branches:** work only on the phase branch given in your brief. Never push, never touch `main`,
  never merge.
- **Build environment (Windows):** Gradle cannot start from the agent's own shell (Java fails with
  "Unable to establish loopback connection", sandbox or not). Run it in a Terminal panel tab
  (`run_in_terminal`, cwd = your worktree; reuse your tab) with this exact line, then read the tab:
  `$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'; $env:ANDROID_HOME = 'C:\Users\Konstantinos\AppData\Local\Android\Sdk'; .\gradlew.bat --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2g' '-Pkotlin.compiler.execution.strategy=in-process' testDebugUnitTest assembleDebug`
  The memory flags are because seven phases build at once on a 32 GB machine. No
  `local.properties` is needed: `ANDROID_HOME` is enough. Baseline on `main`: 156 tests, 0 failures.

## Parallel execution

All seven phases run at the same time, each in its own worktree on its own branch, every branch cut
from `refactor/architecture`. No phase sees another's work until the branches are merged, in the
order 1, 2, 3, 4, 5, 6, 7, by the coordinating session. Therefore:

- **Build on the code as it is on `refactor/architecture`.**
- **Stand-ins for earlier phases.** When your phase needs something an earlier phase produces (a
  type, a file, a seam), create exactly what that phase's **Files** and **Produces** say — same
  paths, same names, same signatures — and only as much of it as your phase uses. Put it in your
  first commit, titled `Stand in for phase N: <what>`. At merge time the owning phase's version
  replaces yours, so do not extend a stand-in beyond the roadmap's signatures.
- **The golden corpus (Phase 1) is not on your branch.** Phases 2–7 pin what they move with their
  own focused tests (copy the relevant phrases from `CommandParserTest` / `EverydayCommandsTest`);
  the full corpus is run over the merged result.
- **Stay inside your phase.** Do not reformat or reorganise files beyond what your tasks need: every
  unnecessary line you touch is a merge conflict with a sibling phase.
- **Phase 7** moves the pure code that exists on `refactor/architecture`; files that earlier phases
  add under `app/.../commands/` are moved into `:core` during the merge.
- When done, end with a short report: branch, commits (one line each), test count and result, every
  stand-in you created, and anything you could not do.
- **Out of scope:** renaming the `com.fastsearch` / `com.bestassistant` packages, the
  applicationId, UI redesign, new commands.

## Review Focus

1. **Cold start from the wake word:** the first request after process start must already see the
   installed integrations and routines ("turn on the kitchen light" must not become a web search).
   Phase 3 adds `RouterStartupTest`.
2. **Fast typing:** a command parsed for an older query must never run for a newer one. Phase 2
   adds `SearchViewModel` test `latestQueryWins`.
3. **Routine steps after the overlay has closed:** intents still start (with `FLAG_ACTIVITY_NEW_TASK`)
   and replies are still spoken. Phase 4 adds `CommandExecutorTest.launchesWhenSurfaceIsGone`.
4. **Pending question ("When should I remind you?") when the activity is recreated:** no crash, and
   the answer is not run as a new command against stale state. Phase 4 adds
   `VoiceSessionTest.questionSurvivesRecreation`.
5. **Integration removed while its command is on screen:** running it says
   `error_integration_removed`, not a crash. Phase 3 adds `CommandRouterTest.removedIntegration`.

---

## Phase 1 — Safety net: golden corpus

**Branch:** `refactor/01-golden-corpus` (from `refactor/architecture`)

**Why:** every later phase moves matching code; nothing today tells us if a sentence changed meaning.

### Task 1.1: Golden corpus test

**Files:**
- Create: `app/src/test/resources/golden/commands.tsv`
- Create: `app/src/test/java/com/bestassistant/commands/GoldenCorpusTest.kt`

- Format: one line per phrase, `phrase<TAB>expected`, where `expected` is
  `CommandParser.parse(phrase, NOW)?.toString() ?: "SEARCH"`. `NOW` is
  `LocalDateTime.of(2026, 10, 17, 8, 15)` (the existing tests' Saturday morning). `#` lines are comments.
- Content: at least 400 phrases. Every phrase already used in `CommandParserTest` and
  `EverydayCommandsTest`, every example in the README's "What you can say" table that is English,
  and for each matcher at least three positives and two near-misses that must stay searches
  ("alarm clock app", "call of duty", "drive files", "ways to save money", "bad weather").
- Integrations: the test installs the same parsers `CommandParserTest` installs (Home Assistant,
  Tasker, Jellyfin), in the order `FastSearchApp` uses, in `@Before`, and clears them in `@After`.
- Regeneration: when the system property `golden.update=true` is set, the test rewrites the file
  from the current parser instead of asserting (wired through `tasks.withType<Test>` in
  `app/build.gradle.kts`, passing `-Pgolden.update`). Reviewers read the diff of the TSV.
- Test: `goldenCorpus()` fails listing every line whose result differs, as
  `phrase: expected X, got Y`.
- Commit: "Pin what every known phrase does in a golden corpus"

### Task 1.2: README matches the English-only app

**Files:** Modify: `README.md`
- Remove the Greek column and the Greek-matching paragraph (Greek was dropped in `bbeb7d5`); keep
  name days, which still accept Greek names.
- Commit: "Say in the README that requests are understood in English"

---

## Phase 2 — Parse once per query

**Branch:** `refactor/02-parse-once` (from `refactor/01-golden-corpus`)

**Why:** `SearchViewModel` parses the same query about eight times per keystroke (lines 195, 207,
216, 258, 280, 401, 450, 457), and the parser builds regexes at run time (`panel()` builds ~40 per
call at `CommandParser.kt:1249`; also `flashlight`, `normalize`, `weatherTail`).

### Task 2.1: Compile every regex once

**Files:** Modify: `app/src/main/java/com/bestassistant/commands/CommandParser.kt`
- `panelNames` becomes a list of `(Regex, SettingsPanel, name)` built once; the torch regex, the two
  `normalize` regexes and the `weatherTail` day patterns become properties.
- Test: golden corpus unchanged.
- Commit: "Compile the parser's patterns once"

### Task 2.2: One parsed command per query in `SearchViewModel`

**Files:**
- Modify: `app/src/main/java/com/fastsearch/assist/SearchViewModel.kt`
- Test: `app/src/test/java/com/fastsearch/assist/ParsedQueryTest.kt`

- **Produces:** a private `parsed: StateFlow<ParsedQuery>` where
  `data class ParsedQuery(val query: String, val command: Command?)`, computed on
  `Dispatchers.Default` with `mapLatest`; every flow that called `CommandParser.parse` derives from it.
  `contactQuery(q)` / `appQuery(q)` take the `ParsedQuery`.
- Extract the query→`ParsedQuery` pipeline into an internal top-level function
  `parsedQueries(queries: Flow<String>, parse: (String) -> Command?): Flow<ParsedQuery>` so it can be
  tested without Android.
- Tests: `parsesEachQueryOnce` (counting fake `parse`, 3 distinct queries → 3 calls) and
  `latestQueryWins` (slow parse of query A, then B; the last emitted `ParsedQuery.query` is B and no
  emission pairs A's command with B).
- Commit: "Parse each query once"

---

## Phase 3 — Router with an explicit order, and no global state

**Branch:** `refactor/03-router` (from `refactor/02-parse-once`)

**Why:** the order of the `?:` chain is the parser's meaning but is written nowhere; integrations'
order depends on a list in `FastSearchApp.kt:103`; `CommandParser.integrations` / `routines` are
global `@Volatile var`s written by `Integrations.kt:66` and `Routines.kt:91`.

### Task 3.1: `Utterance`, `Matcher`, `CommandRouter`

**Files:**
- Create: `app/src/main/java/com/bestassistant/commands/route/Utterance.kt`
- Create: `app/src/main/java/com/bestassistant/commands/route/Matcher.kt`
- Create: `app/src/main/java/com/bestassistant/commands/route/CommandRouter.kt`
- Modify: `CommandParser.kt` (its private matchers become `Matcher`s; `parse` delegates)
- Test: `app/src/test/java/com/bestassistant/commands/route/CommandRouterTest.kt`

- **Produces:**
  - `class Utterance(val raw: String, val now: LocalDateTime)` with lazy `text` (normalised),
    `words`, `digitized`.
  - `interface Matcher { val id: String; fun match(u: Utterance): Command? }`
  - `class CommandRouter(val matchers: List<Matcher>) { fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Command?; fun matching(input: String, now: LocalDateTime): List<String> /* ids of every matcher that accepts it, for tests */ }`
- The router keeps today's order exactly; `CommandParser.parse` delegates to a router built from
  the current globals for now.
- Tests: `firstMatchWins`, `emptyAndTooLongAreSearches` (empty, 161 chars), golden corpus green.
- Commit: "Route requests through an ordered list of matchers"

### Task 3.2: One file per area, the order in one place

**Files:**
- Create in `app/src/main/java/com/bestassistant/commands/match/`: `ClockMatchers.kt` (timer,
  alarm, clockControls), `CalendarMatchers.kt`, `ReminderMatchers.kt`, `DeviceMatchers.kt`
  (flashlight, volume, phoneSettings, battery, panel, camera), `MediaMatchers.kt` (media, music),
  `PlaceMatchers.kt` (navigate, parking, shareLocation), `PeopleMatchers.kt` (calls, call, message),
  `KnowledgeMatchers.kt` (weather, clock, dates, nameDays, dictionary, lookup, currency,
  conversion, chance), `SearchMatchers.kt` (youTube, webSearch, openApp).
- Create: `app/src/main/java/com/bestassistant/commands/route/MatcherOrder.kt`
- Shared helpers (`whenParts`, `clockIn`, `leftover`, `cut`, …) move to
  `commands/match/WhenWords.kt` and `commands/match/Words.kt`.
- **Produces:** `object MatcherOrder { fun builtIn(integrations: List<Matcher>, lateIntegrations: List<Matcher>, routines: Matcher): List<Matcher> }`
  with a one-line comment for every ordering constraint ("media before music: 'play music' resumes").
- Test: golden corpus green; `CommandParser.kt` keeps only `normalize`, `eventTime`, `reminderTime`,
  `reminderAbout` as a facade.
- Commit: "Give each area of requests its own matchers file"

### Task 3.3: Inject the router instead of global state

**Files:**
- Modify: `FastSearchApp.kt`, `Integrations.kt`, `Routines.kt`, `SearchViewModel.kt`,
  `CommandRunner.kt`, `AssistActivity.kt`, `RoutineRunner.kt`, `RoutinesSection.kt`,
  `AppIntegrationHost` (in `Integrations.kt`), both parser tests.
- **Produces:** `FastSearchApp.router: StateFlow<CommandRouter>`, rebuilt from
  `Integrations.installed` and `Routines.state`; its initial value is built synchronously in
  `onCreate` from what is installed. Integration order among themselves is declared in one list in
  `Integrations` (with the Jellyfin-before-Home-Assistant reason), not by constructor order.
- Remove `CommandParser.integrations` and `CommandParser.routines`.
- Tests: `RouterStartupTest.installedIntegrationsAtStartup`, `CommandRouterTest.removedIntegration`
  (a `Command.Integration` whose integration is gone plans to `Step.Failed`), tests build routers
  instead of mutating globals.
- Commit: "Build the router from what is installed instead of global state"

### Task 3.4: Overlaps are explicit

**Files:** Create: `app/src/test/java/com/bestassistant/commands/route/MatcherOverlapTest.kt`
- For every golden phrase, `router.matching(phrase)`; the test holds `allowedOverlaps:
  Set<Set<String>>` (the overlaps that exist today, each with a comment on why the earlier one wins)
  and fails on any new overlap, naming the phrase and matcher ids.
- Commit: "Fail when two matchers start claiming the same phrase"

---

## Phase 4 — Slim `AssistActivity`

**Branch:** `refactor/04-slim-activity` (from `refactor/03-router`)

**Why:** `AssistActivity` (978 lines) runs commands, interprets every `Step`, checks permissions,
runs routines, holds the question/answer state and drives voice input; `RoutineRunner.handle`
interprets `Step` a second time, and spoken answers are built three ways
(`AssistActivity.replyFor`, `Answers.answer`, the `SearchViewModel` flows).

### Task 4.1: `CommandExecutor`

**Files:**
- Create: `app/src/main/java/com/bestassistant/run/CommandExecutor.kt`
- Create: `app/src/main/java/com/bestassistant/run/Surface.kt`
- Modify: `AssistActivity.kt` (`run`, `finishStep`, `launchStep`, `ask`, `answer` delegate)
- Test: `app/src/test/java/com/bestassistant/run/CommandExecutorTest.kt`

- **Produces:**
  - `interface Surface { fun start(intents: List<Intent>): Boolean; fun say(text: String?, then: (() -> Unit)? = null); fun show(text: String); fun ask(question: Step.Ask); fun done() }`
  - `class CommandExecutor(plan: (Command, Contact?) -> Step, reply: (Command, Contact?) -> String?, scope: CoroutineScope, lookupTimeoutMs: Long = 3_000)`
    with `fun execute(command: Command, contact: Contact?, surface: Surface)` and
    `suspend fun executeAndWait(command: Command, contact: Contact?, surface: Surface): Boolean`
    (true when an app was opened).
- The executor owns: lookup-with-timeout, "spoken ?: reply", `then` in the app scope, confirmation
  toast + `done()`, Remote → recurse, Ask → `surface.ask`.
- Tests (fake `Surface`, `Intent` mocked through a test double list): `launchTriesLookupFirst`,
  `lookupTimeoutFallsBack`, `doneSaysSpokenOverReply`, `remoteThatLaunches`, `askGoesToSurface`,
  `noAppSaysErrorNoApp`, `launchesWhenSurfaceIsGone`.
- Commit: "Run steps in one executor instead of in the activity"

### Task 4.2: Routines use the executor

**Files:** Modify: `RoutineRunner.kt` (delete `handle`), `AssistActivity.runRoutine`
- A background `Surface` starts intents with `FLAG_ACTIVITY_NEW_TASK`, speaks and waits, and skips
  `Ask` with the existing log line.
- Commit: "Run routine steps with the same executor"

### Task 4.3: One way to answer information requests

**Files:**
- Create: `app/src/main/java/com/bestassistant/run/InfoReplies.kt`
- Modify: `AssistActivity.replyFor` (removed), `Answers.kt`, `SearchViewModel.kt` UI states
- **Produces:** `class InfoReplies(responder: Responder)` with
  `fun fromLoaded(command: Command, state: SearchUiState): String?` (null while loading) and
  `suspend fun now(command: Command): String?` (looks up, as `Answers` does). Both map the same
  loaded-data types through the same private functions.
- Test: `InfoRepliesTest`: for weather, wiki, currency, definition, agenda, missed calls, the reply
  from a loaded state equals the reply from a direct lookup with the same fake data.
- Commit: "Answer information requests the same way on screen and in routines"

### Task 4.4: Permissions out of the activity

**Files:** Create: `app/src/main/java/com/bestassistant/run/CommandPermissions.kt`; Modify: `AssistActivity.kt`
- **Produces:** `class CommandPermissions(granted: (String) -> Boolean, routineSteps: (String) -> List<Command>, sdk: Int)` with `fun missing(command: Command): List<String>`.
- Test: `CommandPermissionsTest`: AddEvent needs read+write calendar; Remind needs notifications only
  on SDK ≥ 33; a routine asks for the union of its steps, without recursing into routines.
- Commit: "Work out what a command needs to be allowed outside the activity"

### Task 4.5: `VoiceSession`

**Files:** Create: `app/src/main/java/com/fastsearch/assist/VoiceSession.kt`; Modify: `AssistActivity.kt`
- Moves listening, `onSpoken`, `heard`, wake-phrase stripping, `pendingSpoken` with its timeout and
  the pending question (`question`, `questionAt`) out of the activity. The pending question is held
  in the `SearchViewModel` so it survives recreation.
- Test: `VoiceSessionTest.questionSurvivesRecreation`, `spokenTimesOut`, `wakePhraseIsStripped`.
- Done when `AssistActivity.kt` is under 450 lines and keeps only window, blur and animation,
  permission launchers, starting intents and `setContent`.
- Commit: "Move voice input and questions out of the activity"

---

## Phase 5 — Skills, part A: the API and the information skills

**Branch:** `refactor/05-skills-info` (from `refactor/04-slim-activity`)

**Why:** a command's matcher, how it runs, what it says and how it shows are in different files;
`Command`'s flags (`isInformation`, `needsLocation`, …) are `when` lists to keep in sync by hand.

### Task 5.1: The `Skill` API, with Weather

**Files:**
- Create: `app/src/main/java/com/bestassistant/skills/Skill.kt`, `skills/SkillRegistry.kt`
- Create: `app/src/main/java/com/bestassistant/skills/weather/WeatherSkill.kt`
- Modify: `Command.kt`, `CommandRunner.kt`, `Responder.kt`, `InfoReplies.kt`, `MatcherOrder.kt`,
  `AnswerCards.kt`, `AssistantRows.kt`
- **Produces:**
  - `enum class Requirement { LOCATION, CALENDAR_READ, CALENDAR_WRITE, CALL_LOG, NOTIFICATIONS, MEDIA_SESSION, CONTACT }`
  - `enum class Kind { ACTION, INFORMATION, NEEDS_CONTACT, OPEN_APP }`
  - `interface Skill<C : Command> { val id: String; val type: KClass<C>; val matchers: List<Matcher>; val kind: Kind; fun needs(c: C): Set<Requirement>; fun plan(c: C, contact: Contact?): Step; fun reply(c: C, contact: Contact?): String?; suspend fun answer(c: C): String? = null }`
  - `class SkillRegistry(skills: List<Skill<*>>) { fun of(c: Command): Skill<*> }`
- `Command.isInformation`, `needsLocation`, `needsCalendar`, `needsCallLog`, `usesMediaSession`,
  `needsContact`, `isSelfContained` become extension functions that read the registry; the
  `when`s in `Command.kt` go.
- Weather's matcher, plan, replies, answer and loader move into `skills/weather/`.
- Test: `SkillRegistryTest.everyCommandHasOneSkill` (every `Command` subclass, via
  `Command::class.sealedSubclasses`, maps to exactly one skill), golden corpus green.
- Commit: "Group each capability into a skill, starting with the weather"

### Task 5.2–5.5: Information skills, one commit each

Same shape as Weather, each in `skills/<area>/`:
- 5.2 `knowledge/` — Lookup, Define, Spell. Commit: "Make Wikipedia and the dictionary skills"
- 5.3 `facts/` — Clock, Convert, Currency, DaysUntil, WhatDay, Chance. Commit: "Make time, units, currencies and chance skills"
- 5.4 `namedays/` — NameDays, NameDay. Commit: "Make name days a skill"
- 5.5 `calendar/` — Agenda, NextEvent, AddEvent; `calls/` — MissedCalls, CallBack. Commit: "Make the calendar and call history skills"

Each: golden corpus green; `everyCommandHasOneSkill` still green (the not-yet-migrated commands are
served by a temporary `LegacySkill` over `CommandRunner` / `Responder`, deleted in Phase 6).

---

## Phase 6 — Skills, part B: the action skills and integrations

**Branch:** `refactor/06-skills-actions` (from `refactor/05-skills-info`)

Same shape, one commit each:
- 6.1 `clock/` — SetAlarm, ShowAlarms, SetTimer, ShowTimers, DismissAlarm, SnoozeAlarm, StopTimer
- 6.2 `device/` — Flashlight, Volume, Brightness, Ringer, OpenPanel, Battery, Camera
- 6.3 `media/` — Media, NowPlaying, LikeSong, Shuffle, Repeat, PlayMusic
- 6.4 `people/` — Call, DialNumber, Message, ShareLocation
- 6.5 `places/` — Navigate, SaveParking, FindCar
- 6.6 `reminders/` — Remind, ShowReminders, CancelReminders
- 6.7 `search/` — WebSearch, YouTubeSearch, OpenApp; `routines/` — Routine
- 6.8 `IntegrationSkill`: one adapter skill for `Command.Integration` that dispatches to the
  installed `Integration` by id; delete `LegacySkill`, and `CommandRunner.plan` /
  `Responder.forCommand` dispatch. Commit: "Run integrations' requests as a skill and drop the old dispatch"

Done when `grep -rn "is Command\." app/src/main` finds no `when` over all commands outside
`skills/` and the UI's card rendering, and `CommandRunner.kt` / `Responder.kt` are gone or only
hold shared helpers (`Torch`, time text).

---

## Phase 7 — `:core`, a pure JVM module

**Branch:** `refactor/07-core-module` (from `refactor/06-skills-actions`)

### Task 7.1: Create `:core` and move the pure code

**Files:**
- Create: `core/build.gradle.kts` (`org.jetbrains.kotlin.jvm`, JUnit 4), add to `settings.gradle.kts`
  and the version catalog.
- Move: `Command.kt` and its types, `commands/route/`, `commands/match/`, `Spoken`, `Dates`,
  `ReminderTimes`, `UnitConverter`, `WorldClock`, `Currencies` (parsing), `Calculator`,
  `FuzzyMatcher`, `NameDayCalendar`, and their tests. Packages stay the same.
- Drop `@Immutable` from `Command.kt` and `UnitConverter.kt`; add
  `app/compose-stability.conf` listing `com.bestassistant.commands.*` and point the Compose
  compiler's `stabilityConfigurationFiles` at it.
- `:app` and `:integration-api` depend on `:core`.
- Test: `gradlew :core:test` runs the parser, corpus and overlap tests without Android; the full
  build stays green.
- Commit: "Move request understanding into a pure Kotlin module"
