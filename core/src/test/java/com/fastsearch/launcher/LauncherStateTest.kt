package com.fastsearch.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherStateTest {
    private data class App(val key: LauncherAppKey, val label: String)

    private val mail = App(LauncherAppKey("com.mail", "com.mail.Main", 0), "Mail")
    private val mailCompose = App(LauncherAppKey("com.mail", "com.mail.Compose", 0), "Compose")
    private val workMail = App(LauncherAppKey("com.mail", "com.mail.Main", 10), "Mail")
    private val maps = App(LauncherAppKey("com.maps", "com.maps.Main", 0), "Maps")

    private fun shortcut(app: App, id: String, activity: String? = app.key.activityName, enabled: Boolean = true) =
        LauncherShortcut(app.key.packageName, id, app.key.userSerial, activity, id, null, enabled)

    private fun shown(apps: List<App>, state: LauncherState) = asInLauncher(apps, state, App::key) { app, label -> app.copy(label = label) }

    /** The names PocketLauncher's copy and `docs/contracts/pocketsearch-launcher-state.md` use. */
    @Test fun contractNames_matchTheDoc() {
        assertEquals(1, LauncherStateContract.VERSION)
        assertEquals(
            listOf("io.github.ninock.pocketlauncher", "io.github.ninock.pocketlauncher.preview", "io.github.ninock.pocketlauncher.debug"),
            LauncherStateContract.PACKAGES,
        )
        assertEquals("io.github.ninock.pocketlauncher.launcherstate", LauncherStateContract.authority("io.github.ninock.pocketlauncher"))
        assertEquals(
            listOf("hidden", "labels", "shortcuts"),
            listOf(LauncherStateContract.PATH_HIDDEN, LauncherStateContract.PATH_LABELS, LauncherStateContract.PATH_SHORTCUTS),
        )
        assertEquals(listOf("info", "shortcut_intent"), listOf(LauncherStateContract.METHOD_INFO, LauncherStateContract.METHOD_SHORTCUT_INTENT))
        assertEquals(
            listOf("contract_version", "sharing", "package", "user_serial", "intent"),
            listOf(
                LauncherStateContract.KEY_CONTRACT_VERSION,
                LauncherStateContract.KEY_SHARING,
                LauncherStateContract.KEY_PACKAGE,
                LauncherStateContract.KEY_USER_SERIAL,
                LauncherStateContract.KEY_INTENT,
            ),
        )
        assertEquals(
            listOf("package", "activity", "user_serial", "label", "id", "short_label", "long_label", "enabled"),
            listOf(
                LauncherStateContract.COLUMN_PACKAGE,
                LauncherStateContract.COLUMN_ACTIVITY,
                LauncherStateContract.COLUMN_USER_SERIAL,
                LauncherStateContract.COLUMN_LABEL,
                LauncherStateContract.COLUMN_ID,
                LauncherStateContract.COLUMN_SHORT_LABEL,
                LauncherStateContract.COLUMN_LONG_LABEL,
                LauncherStateContract.COLUMN_ENABLED,
            ),
        )
    }

    @Test fun shared_onlyWithACurrentLauncherThatShares() {
        assertTrue(isShared(1, true))
        assertTrue(isShared(2, true))
        assertFalse(isShared(1, false))
        assertFalse(isShared(0, true))
        assertFalse(isShared(null, true))
        assertFalse(isShared(1, null))
    }

    @Test fun nothingShared_isTheSameList() {
        val apps = listOf(mail, maps)
        assertSame(apps, shown(apps, LauncherState.NONE))
    }

    @Test fun hiddenApps_leave_perProfileAndActivity() {
        val state = LauncherState(setOf(mail.key), emptyMap(), emptyList())
        assertEquals(listOf(mailCompose, workMail, maps), shown(listOf(mail, mailCompose, workMail, maps), state))
    }

    @Test fun renamedApps_takeTheLaunchersLabel() {
        val state = LauncherState(emptySet(), mapOf(maps.key to "Directions"), emptyList())
        assertEquals(listOf("Mail", "Directions"), shown(listOf(mail, maps), state).map { it.label })
    }

    @Test fun shortcuts_joinTheirShownApp_inTheLaunchersOrder() {
        val state = LauncherState(
            setOf(mail.key),
            emptyMap(),
            listOf(
                shortcut(maps, "home"),
                shortcut(mail, "inbox"),
                shortcut(workMail, "compose"),
                shortcut(maps, "off", enabled = false),
                shortcut(maps, "loose", activity = null),
                shortcut(App(LauncherAppKey("com.gone", "com.gone.Main", 0), "Gone"), "x"),
            ),
        )
        val apps = shown(listOf(mail, workMail, maps), state)
        val joined = shortcutsOf(apps, state, App::key).map { (shortcut, app) -> shortcut.id to app }
        assertEquals(listOf("home" to maps, "compose" to workMail, "loose" to maps), joined)
    }
}
