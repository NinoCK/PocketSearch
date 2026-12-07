package com.fastsearch.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Telephony
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import com.fastsearch.icons.ThemedIconRenderer
import com.fastsearch.icons.ThemedIconStyle
import com.fastsearch.launcher.LauncherAppKey
import com.fastsearch.launcher.LauncherShortcut
import com.fastsearch.launcher.LauncherState
import com.fastsearch.launcher.asInLauncher
import com.fastsearch.launcher.shortcutsOf
import com.fastsearch.search.SearchKey
import com.fastsearch.ui.theme.colorSchemeFor
import com.fastsearch.ui.theme.isDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.math.roundToInt

@Immutable
data class AppEntry(
    /** Stable identity across refreshes: component + profile; for a shortcut, `shortcut:` + profile, package and id. */
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    /** The profile's serial number, as PocketLauncher tells profiles apart. */
    val userSerial: Long,
    val isWorkProfile: Boolean,
    val isSystemApp: Boolean,
    /** The names it is found by: its label, and for an app renamed in PocketLauncher its own name as well. */
    val searchKeys: List<SearchKey>,
    /** Set for one of PocketLauncher's shortcuts, opened through the launcher; [component] is then its app's. */
    val shortcut: LauncherShortcut? = null,
    /** The app whose icon it shows: its own [key], or for a shortcut its app's. */
    val iconKey: String = key,
    /** The name of its app as shown: its [label], or for a shortcut its app's. */
    val appLabel: String = label,
)

/**
 * Index of launchable activities across all of the user's profiles, kept fresh through
 * [LauncherApps.Callback], with an icon cache sized for instant result rendering.
 *
 * Icons are drawn off the main thread, in the theme's colours when the [settings] turn themed icons on (Android 13+,
 * [ThemedIconRenderer]). When what they are drawn in changes (that setting, the theme), the cache is emptied and
 * [iconVersion] moves on.
 */
class AppRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: StateFlow<AppSettings>,
    launcher: StateFlow<LauncherState?>,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val density = context.resources.displayMetrics.densityDpi
    private val iconSizePx = (ICON_DP * context.resources.displayMetrics.density).roundToInt()

    private val state = MutableStateFlow<List<AppEntry>>(emptyList())

    /**
     * The apps as the results show them: as PocketLauncher's drawer does while it shares its state (hidden apps left
     * out, renamed ones by the name given there), otherwise as the system lists them. Empty until what PocketLauncher
     * shared last has been read back, so hidden apps never show for a moment.
     */
    val apps: StateFlow<List<AppEntry>> = combine(state, launcher.filterNotNull(), ::shownInLauncher)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** PocketLauncher's shortcuts of the apps in [apps], as results; none while it shares nothing. */
    val shortcuts: StateFlow<List<AppEntry>> = combine(apps, launcher.filterNotNull(), ::launcherShortcuts)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val activityInfo = HashMap<String, LauncherActivityInfo>()
    private val loadMutex = Mutex()
    private var prewarmJob: Job? = null

    private val icons = object : LruCache<String, ImageBitmap>(ICON_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private val renderer = ThemedIconRenderer()
    private val styleLock = Any()

    /** The style [icons] are drawn in; null until first worked out. Guarded by [styleLock]. */
    private var style: ThemedIconStyle? = null
    private val styleVersion = MutableStateFlow(0)

    /** Moves on each time icons start being drawn in a new style (themed icons, the theme's colours): shown icons load again. */
    val iconVersion: StateFlow<Int> = styleVersion.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = invalidate(packageName)
        override fun onPackageAdded(packageName: String, user: UserHandle) = invalidate(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = invalidate(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach(::invalidate)

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach(::invalidate)
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        // Themed icons follow their setting and the theme their colours come from.
        scope.launch {
            settings.map { Triple(it.themedIcons, it.theme, it.dynamicColor) }.distinctUntilChanged().collect { restyle() }
        }
    }

    fun refresh() {
        scope.launch(Dispatchers.IO) { load() }
    }

    private suspend fun load() = loadMutex.withLock {
        val myUser = Process.myUserHandle()
        val infos = HashMap<String, LauncherActivityInfo>()
        val entries = launcherApps.profiles.flatMap { user ->
            if (user != myUser && userManager.isQuietModeEnabled(user)) return@flatMap emptyList()
            val serial = userManager.getSerialNumberForUser(user)
            runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList()).map { info ->
                val key = "${info.componentName.flattenToShortString()}#$serial"
                infos[key] = info
                val label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName }
                AppEntry(
                    key = key,
                    label = label,
                    packageName = info.componentName.packageName,
                    component = info.componentName,
                    user = user,
                    userSerial = serial,
                    isWorkProfile = user != myUser,
                    isSystemApp = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                    searchKeys = listOf(SearchKey.of(label, info.componentName.packageName)),
                )
            }
        }.sortedBy { it.label.lowercase() }

        synchronized(activityInfo) {
            activityInfo.clear()
            activityInfo.putAll(infos)
        }
        state.value = entries
        prewarmIcons(entries)
    }

    /** [raw] as PocketLauncher shows it ([apps]): renamed apps keep their own name as a second way to find them. */
    private fun shownInLauncher(raw: List<AppEntry>, launcher: LauncherState): List<AppEntry> {
        if (launcher.hidden.isEmpty() && launcher.labels.isEmpty()) return raw
        return asInLauncher(raw, launcher, ::launcherKey) { entry, label ->
            entry.copy(label = label, appLabel = label, searchKeys = listOf(SearchKey.of(label, entry.packageName)) + entry.searchKeys)
        }.sortedBy { it.label.lowercase() }
    }

    /** PocketLauncher's enabled shortcuts of the shown [apps], each a result with its app's icon. */
    private fun launcherShortcuts(apps: List<AppEntry>, launcher: LauncherState): List<AppEntry> =
        shortcutsOf(apps, launcher, ::launcherKey).map { (shortcut, app) ->
            AppEntry(
                key = "shortcut:${shortcut.userSerial}/${shortcut.packageName}/${shortcut.id}",
                label = shortcut.shortLabel,
                packageName = app.packageName,
                component = app.component,
                user = app.user,
                userSerial = app.userSerial,
                isWorkProfile = app.isWorkProfile,
                isSystemApp = app.isSystemApp,
                searchKeys = listOfNotNull(
                    SearchKey.of(shortcut.shortLabel),
                    shortcut.longLabel?.takeIf { it != shortcut.shortLabel }?.let { SearchKey.of(it) },
                ),
                shortcut = shortcut,
                iconKey = app.key,
                appLabel = app.label,
            )
        }

    private fun launcherKey(entry: AppEntry) = LauncherAppKey(entry.packageName, entry.component.className, entry.userSerial)

    private fun invalidate(packageName: String) {
        icons.snapshot().keys.filter { it.startsWith("$packageName/") }.forEach { icons.remove(it) }
        refresh()
    }

    /** Decodes icons in the background so results render with icons on the first frame. */
    private fun prewarmIcons(entries: List<AppEntry>) {
        prewarmJob?.cancel()
        prewarmJob = scope.launch(Dispatchers.IO) {
            for (entry in entries) {
                if (icons.get(entry.key) == null) loadIconBlocking(entry)
                yield()
            }
        }
    }

    /**
     * Works out again the style icons are drawn in, after a setting or the configuration changed (dark mode, new
     * wallpaper colours); when it is a new one, every icon is drawn again, those on screen first as they ask.
     */
    fun restyle() {
        scope.launch(Dispatchers.IO) {
            val changed = synchronized(styleLock) {
                val was = style
                val next = resolveStyle()
                style = next
                (was != null && was != next).also { if (it) icons.evictAll() }
            }
            if (changed) {
                styleVersion.update { it + 1 }
                loadMutex.withLock { prewarmIcons(state.value) }
            }
        }
    }

    private fun currentStyle(): ThemedIconStyle = synchronized(styleLock) { style ?: resolveStyle().also { style = it } }

    /** The style the settings and the configuration call for now, in the colours PocketSearch's screens have. */
    private fun resolveStyle(): ThemedIconStyle {
        val now = settings.value
        return ThemedIconStyle.of(now.themedIcons, Build.VERSION.SDK_INT) {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val scheme = colorSchemeFor(context, now.theme.isDark(night), now.dynamicColor)
            scheme.primaryContainer.toArgb() to scheme.onPrimaryContainer.toArgb()
        }
    }

    fun cachedIcon(key: String): ImageBitmap? = icons.get(key)

    suspend fun icon(entry: AppEntry): ImageBitmap? =
        icons.get(entry.iconKey) ?: withContext(Dispatchers.IO) { loadIconBlocking(entry) }

    private fun loadIconBlocking(entry: AppEntry): ImageBitmap? {
        val info = synchronized(activityInfo) { activityInfo[entry.iconKey] } ?: return null
        val style = currentStyle()
        val icon = runCatching {
            drawIcon(info, entry.user, style).toBitmap(iconSizePx, iconSizePx).asImageBitmap()
        }.getOrNull() ?: return null
        // One drawn in a style that has changed since is shown to whoever asked, but never kept.
        synchronized(styleLock) { if (this.style == style) icons.put(entry.iconKey, icon) }
        return icon
    }

    /** The app's icon as the results show it: in the theme's colours when [style] themes it, badged for a work profile. */
    private fun drawIcon(info: LauncherActivityInfo, user: UserHandle, style: ThemedIconStyle): Drawable {
        if (!style.isOn || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return info.getBadgedIcon(density)
        // What getBadgedIcon does, with the themed icon in between.
        val icon = info.getIcon(density)
        val themed = renderer.render(icon, style, iconSizePx)?.toDrawable(context.resources)
        return context.packageManager.getUserBadgedIcon(themed ?: icon, user)
    }

    fun launch(entry: AppEntry, sourceBounds: Rect?, options: Bundle?): Boolean = runCatching {
        launcherApps.startMainActivity(entry.component, entry.user, sourceBounds, options)
    }.isSuccess

    fun openAppInfo(entry: AppEntry, sourceBounds: Rect?): Boolean = runCatching {
        launcherApps.startAppDetailsActivity(entry.component, entry.user, sourceBounds, null)
    }.isSuccess

    fun uninstallIntent(entry: AppEntry): Intent =
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", entry.packageName, null))
            .putExtra(Intent.EXTRA_USER, entry.user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Apps to show before anything is typed: the user's most used apps, topped up with
     * the device's default dialer, messages, browser and camera on a fresh install.
     */
    fun suggestions(all: List<AppEntry>, usage: UsageStore, limit: Int): List<AppEntry> {
        val now = System.currentTimeMillis()
        val used = all
            .map { it to usage.frecency(it.key, now) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { it.first }
        if (used.size >= limit) return used.take(limit)

        val byPackage = all.filter { !it.isWorkProfile }.associateBy { it.packageName }
        val defaults = (defaultPackages() + POPULAR_PACKAGES).mapNotNull { byPackage[it] }
        return (used + defaults).distinctBy { it.key }.take(limit)
    }

    private fun defaultPackages(): List<String> {
        val pm = context.packageManager
        fun resolve(intent: Intent) =
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.takeIf { it != "android" } // "android" is the chooser, meaning no default is set
        return listOfNotNull(
            resolve(Intent(Intent.ACTION_DIAL)),
            runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
            resolve(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            resolve(Intent(MediaStore.ACTION_IMAGE_CAPTURE)),
        )
    }

    private companion object {
        const val ICON_DP = 56
        const val ICON_CACHE_BYTES = 24 * 1024 * 1024
        val POPULAR_PACKAGES = listOf(
            "com.google.android.apps.photos", "com.sec.android.gallery3d",
            "com.google.android.gm", "com.google.android.apps.maps",
            "com.whatsapp", "com.google.android.youtube", "com.spotify.music",
            "com.android.vending", "com.google.android.calendar", "com.android.settings",
        )
    }
}
