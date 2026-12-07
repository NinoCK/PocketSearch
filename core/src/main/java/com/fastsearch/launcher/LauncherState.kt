package com.fastsearch.launcher

/**
 * PocketSearch's names for PocketLauncher's launcher-state contract (`docs/contracts/pocketsearch-launcher-state.md`):
 * what the launcher shares so the app results match its drawer. The launcher keeps its own copy of these names; there is
 * no shared library.
 */
object LauncherStateContract {
    /** The contract version PocketSearch needs (`info`'s `contract_version`): below it, the launcher is too old. */
    const val VERSION = 1

    const val RELEASE_PACKAGE = "io.github.ninock.pocketlauncher"
    const val PREVIEW_PACKAGE = "io.github.ninock.pocketlauncher.preview"
    const val DEBUG_PACKAGE = "io.github.ninock.pocketlauncher.debug"

    /** PocketLauncher's builds. Only the one that is the home app is read. */
    val PACKAGES: List<String> = listOf(RELEASE_PACKAGE, PREVIEW_PACKAGE, DEBUG_PACKAGE)

    /** The provider's authority in the launcher build [packageName]: the package name plus `.launcherstate`. */
    fun authority(packageName: String): String = "$packageName.launcherstate"

    const val PATH_HIDDEN = "hidden"
    const val PATH_LABELS = "labels"
    const val PATH_SHORTCUTS = "shortcuts"

    /** Answers [KEY_CONTRACT_VERSION] and [KEY_SHARING]. */
    const val METHOD_INFO = "info"

    /**
     * Answers [KEY_INTENT], a PendingIntent that opens the shortcut whose id is `arg`, of the app [KEY_PACKAGE] in the
     * profile [KEY_USER_SERIAL] (both in the extras), through the launcher; no [KEY_INTENT] when it won't open it.
     */
    const val METHOD_SHORTCUT_INTENT = "shortcut_intent"

    const val KEY_CONTRACT_VERSION = "contract_version"
    const val KEY_SHARING = "sharing"
    const val KEY_PACKAGE = "package"
    const val KEY_USER_SERIAL = "user_serial"
    const val KEY_INTENT = "intent"

    const val COLUMN_PACKAGE = "package"
    const val COLUMN_ACTIVITY = "activity"
    const val COLUMN_USER_SERIAL = "user_serial"
    const val COLUMN_LABEL = "label"
    const val COLUMN_ID = "id"
    const val COLUMN_SHORT_LABEL = "short_label"
    const val COLUMN_LONG_LABEL = "long_label"
    const val COLUMN_ENABLED = "enabled"
}

/** One app as the launcher names it: its package, launcher activity (full class name) and profile's user serial. */
data class LauncherAppKey(val packageName: String, val activityName: String, val userSerial: Long)

/**
 * One of an app's shortcuts as the launcher shares it: the shortcut [id] of the app [packageName] in profile
 * [userSerial], the activity it belongs to ([activityName], null when the app didn't say), its labels, and whether it
 * can be opened.
 */
data class LauncherShortcut(
    val packageName: String,
    val id: String,
    val userSerial: Long,
    val activityName: String?,
    val shortLabel: String,
    val longLabel: String?,
    val enabled: Boolean,
)

/** What the launcher shares: the [hidden] apps, the [labels] given to apps, and the shown apps' [shortcuts]. */
data class LauncherState(
    val hidden: Set<LauncherAppKey>,
    val labels: Map<LauncherAppKey, String>,
    val shortcuts: List<LauncherShortcut>,
) {
    companion object {
        /** Nothing shared: no launcher, an old one, or sharing turned off. */
        val NONE = LauncherState(emptySet(), emptyMap(), emptyList())
    }
}

/** Whether the launcher's `info` answer ([contractVersion], [sharing]; null when missing) means its state is to be read. */
fun isShared(contractVersion: Int?, sharing: Boolean?): Boolean =
    contractVersion != null && contractVersion >= LauncherStateContract.VERSION && sharing == true

/**
 * [apps] as the launcher shows them: the hidden ones left out, and the renamed ones [rename]d to the launcher's label.
 * [keyOf] is an app's key in the launcher's terms. Order is kept.
 */
fun <T> asInLauncher(apps: List<T>, state: LauncherState, keyOf: (T) -> LauncherAppKey, rename: (T, String) -> T): List<T> {
    if (state.hidden.isEmpty() && state.labels.isEmpty()) return apps
    return apps.mapNotNull { app ->
        val key = keyOf(app)
        when {
            key in state.hidden -> null
            else -> state.labels[key]?.let { rename(app, it) } ?: app
        }
    }
}

/**
 * The launcher's enabled shortcuts of the shown [apps], each with its app: the app with the shortcut's activity, or for
 * a shortcut without one the first of its app's shown activities in that profile. Shortcuts of apps not shown (hidden,
 * uninstalled, in a paused profile) are left out. The launcher's order is kept.
 */
fun <T> shortcutsOf(apps: List<T>, state: LauncherState, keyOf: (T) -> LauncherAppKey): List<Pair<LauncherShortcut, T>> {
    if (state.shortcuts.isEmpty()) return emptyList()
    val byKey = apps.associateBy(keyOf)
    val byApp = HashMap<Pair<String, Long>, T>()
    for (app in apps) {
        val key = keyOf(app)
        byApp.getOrPut(key.packageName to key.userSerial) { app }
    }
    return state.shortcuts.mapNotNull { shortcut ->
        if (!shortcut.enabled) return@mapNotNull null
        val activity = shortcut.activityName
        val app = if (activity != null) {
            byKey[LauncherAppKey(shortcut.packageName, activity, shortcut.userSerial)]
        } else {
            byApp[shortcut.packageName to shortcut.userSerial]
        }
        app?.let { shortcut to it }
    }
}
