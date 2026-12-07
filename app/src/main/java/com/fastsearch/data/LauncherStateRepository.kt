package com.fastsearch.data

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ContentProviderClient
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import androidx.core.os.BundleCompat
import com.fastsearch.launcher.LauncherAppKey
import com.fastsearch.launcher.LauncherShortcut
import com.fastsearch.launcher.LauncherState
import com.fastsearch.launcher.LauncherStateContract
import com.fastsearch.launcher.isShared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What PocketLauncher shares while it is the home app (`docs/contracts/pocketsearch-launcher-state.md`): its hidden
 * apps, the names given to apps there, and the shown apps' shortcuts, so the app results match its drawer.
 *
 * Nothing here ever holds up a search: [state] is what was read last, kept on disk (never backed up) and read back
 * first; the launcher is read again in the background when the process starts, each time the overlay comes up
 * ([watch]) and when the launcher says something changed, while the overlay is up. A launcher that is missing, too old,
 * refuses or isn't sharing means [LauncherState.NONE], and what was kept is dropped; a read that fails otherwise keeps
 * the last state.
 */
class LauncherStateRepository(private val context: Context, scope: CoroutineScope) {
    private val resolver = context.contentResolver
    private val reads = Channel<Unit>(Channel.CONFLATED)
    private val current = MutableStateFlow<LauncherState?>(null)

    /** What the launcher shares; null only until what was kept has been read back. */
    val state: StateFlow<LauncherState?> = current.asStateFlow()

    @Volatile
    private var watching = false

    /** The authority [observer] listens to; touched only by the read loop. */
    private var observed: String? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            reads.trySend(Unit)
        }
    }

    init {
        scope.launch(Dispatchers.IO) {
            current.value = runCatching { LauncherStateCodec.decode(prefs().getString(KEY_STATE, null)) }.getOrNull()
                ?: LauncherState.NONE
            reads.trySend(Unit)
            reads.consumeEach { readAndObserve() }
        }
    }

    /** The overlay came up: read again, and follow the launcher's change notices until [unwatch]. */
    fun watch() {
        watching = true
        reads.trySend(Unit)
    }

    /** The overlay went: stop following the launcher's changes. */
    fun unwatch() {
        watching = false
        reads.trySend(Unit)
    }

    private fun readAndObserve() {
        val launcher = homeLauncher()
        read(launcher)?.let { next ->
            if (next != current.value) {
                current.value = next
                store(next)
            }
        }
        observe(if (watching) launcher else null)
    }

    /** The launcher's state, [LauncherState.NONE] when it shares nothing, or null to keep the last one (a failed read). */
    private fun read(launcher: String?): LauncherState? {
        if (launcher == null) return LauncherState.NONE
        val client = try {
            resolver.acquireUnstableContentProviderClient(LauncherStateContract.authority(launcher))
        } catch (_: SecurityException) {
            null
        } ?: return LauncherState.NONE
        return try {
            val info = client.call(LauncherStateContract.METHOD_INFO, null, null)
            val version = info?.takeIf { it.containsKey(LauncherStateContract.KEY_CONTRACT_VERSION) }
                ?.getInt(LauncherStateContract.KEY_CONTRACT_VERSION)
            val sharing = info?.takeIf { it.containsKey(LauncherStateContract.KEY_SHARING) }?.getBoolean(LauncherStateContract.KEY_SHARING)
            if (!isShared(version, sharing)) return LauncherState.NONE
            val hidden = client.rows(launcher, LauncherStateContract.PATH_HIDDEN) { appKey() }.toSet()
            val labels = client.rows(launcher, LauncherStateContract.PATH_LABELS) {
                appKey()?.let { key -> string(LauncherStateContract.COLUMN_LABEL)?.trim()?.takeIf { it.isNotEmpty() }?.let { key to it } }
            }.toMap()
            val shortcuts = client.rows(launcher, LauncherStateContract.PATH_SHORTCUTS) { shortcut() }
            LauncherState(hidden, labels, shortcuts)
        } catch (_: SecurityException) {
            // Refused: the launcher doesn't know the key this PocketSearch is signed with.
            LauncherState.NONE
        } catch (_: Exception) {
            // The launcher died or was updated mid-read: keep what we had.
            null
        } finally {
            client.close()
        }
    }

    /** Opens [shortcut] through the launcher, the only app that may; false when it won't or can't. */
    suspend fun open(shortcut: LauncherShortcut): Boolean = withContext(Dispatchers.IO) {
        val launcher = homeLauncher() ?: return@withContext false
        val client = try {
            resolver.acquireUnstableContentProviderClient(LauncherStateContract.authority(launcher))
        } catch (_: SecurityException) {
            null
        } ?: return@withContext false
        try {
            val extras = Bundle().apply {
                putString(LauncherStateContract.KEY_PACKAGE, shortcut.packageName)
                putLong(LauncherStateContract.KEY_USER_SERIAL, shortcut.userSerial)
            }
            val answer = client.call(LauncherStateContract.METHOD_SHORTCUT_INTENT, shortcut.id, extras)
                ?: return@withContext false
            answer.classLoader = PendingIntent::class.java.classLoader
            val intent = BundleCompat.getParcelable(answer, LauncherStateContract.KEY_INTENT, PendingIntent::class.java)
                ?: return@withContext false
            intent.send(context, 0, null, null, null, null, sendOptions())
            true
        } catch (_: Exception) {
            // Cancelled, refused, or the launcher died meanwhile.
            false
        } finally {
            client.close()
        }
    }

    /**
     * Android 14+ lets a PendingIntent made by another app start an activity only with its sender's say-so: the overlay
     * is in front, so it lends its own right (the launcher, which made it, lends none).
     */
    private fun sendOptions(): Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
        } else {
            @Suppress("DEPRECATION")
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        }
        return ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle()
    }

    /**
     * The PocketLauncher build that is the home app and has the provider, or null: another home app (or none chosen)
     * means nothing is shared, and the launcher process isn't woken for it.
     */
    private fun homeLauncher(): String? = try {
        val pm = context.packageManager
        val home = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        home?.takeIf { it in LauncherStateContract.PACKAGES }
            ?.takeIf { pm.resolveContentProvider(LauncherStateContract.authority(it), 0)?.packageName == it }
    } catch (_: RuntimeException) {
        null
    }

    /** Follows [launcher]'s change notices, or none when null. */
    private fun observe(launcher: String?) {
        val authority = launcher?.let(LauncherStateContract::authority)
        if (authority == observed) return
        if (observed != null) resolver.unregisterContentObserver(observer)
        observed = null
        if (authority == null) return
        try {
            resolver.registerContentObserver(root(authority), true, observer)
            observed = authority
        } catch (_: SecurityException) {
            // The provider went between finding it and listening; the next read tries again.
        }
    }

    private fun store(state: LauncherState) {
        prefs().edit {
            if (state == LauncherState.NONE) remove(KEY_STATE) else putString(KEY_STATE, LauncherStateCodec.encode(state))
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun <T> ContentProviderClient.rows(launcher: String, path: String, row: Cursor.() -> T?): List<T> {
        val uri = root(LauncherStateContract.authority(launcher)).buildUpon().appendPath(path).build()
        return query(uri, null, null, null, null)?.use { cursor ->
            buildList { while (cursor.moveToNext()) cursor.row()?.let(::add) }
        }.orEmpty()
    }

    private fun root(authority: String): Uri = Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(authority).build()

    private fun Cursor.string(column: String): String? {
        val index = getColumnIndex(column)
        return if (index < 0 || isNull(index)) null else getString(index)
    }

    private fun Cursor.long(column: String): Long? {
        val index = getColumnIndex(column)
        return if (index < 0 || isNull(index)) null else getLong(index)
    }

    private fun Cursor.appKey(): LauncherAppKey? {
        val packageName = string(LauncherStateContract.COLUMN_PACKAGE)?.takeIf { it.isNotEmpty() } ?: return null
        val activity = string(LauncherStateContract.COLUMN_ACTIVITY)?.takeIf { it.isNotEmpty() } ?: return null
        val serial = long(LauncherStateContract.COLUMN_USER_SERIAL) ?: return null
        return LauncherAppKey(packageName, activity, serial)
    }

    private fun Cursor.shortcut(): LauncherShortcut? {
        val packageName = string(LauncherStateContract.COLUMN_PACKAGE)?.takeIf { it.isNotEmpty() } ?: return null
        val id = string(LauncherStateContract.COLUMN_ID)?.takeIf { it.isNotEmpty() } ?: return null
        val serial = long(LauncherStateContract.COLUMN_USER_SERIAL) ?: return null
        val label = string(LauncherStateContract.COLUMN_SHORT_LABEL)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return LauncherShortcut(
            packageName = packageName,
            id = id,
            userSerial = serial,
            activityName = string(LauncherStateContract.COLUMN_ACTIVITY)?.takeIf { it.isNotEmpty() },
            shortLabel = label,
            longLabel = string(LauncherStateContract.COLUMN_LONG_LABEL)?.trim()?.takeIf { it.isNotEmpty() },
            enabled = long(LauncherStateContract.COLUMN_ENABLED) == 1L,
        )
    }

    private companion object {
        /** Kept apart from the other settings, and left out of backups: it lists the apps the user hid. */
        const val PREFS = "launcher_state"
        const val KEY_STATE = "state"
    }
}
