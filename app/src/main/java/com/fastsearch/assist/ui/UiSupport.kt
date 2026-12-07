package com.fastsearch.assist.ui

import android.app.ActivityOptions
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.bestassistant.commands.Command
import com.fastsearch.FastSearchApp
import com.fastsearch.data.AppEntry
import com.fastsearch.data.Contact
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/** Everything the overlay can do; implemented by the voice session, over the activity, which owns launching. */
interface SearchActions {
    fun launchApp(entry: AppEntry, bounds: Rect?)
    fun appInfo(entry: AppEntry, bounds: Rect?)
    fun uninstall(entry: AppEntry)
    fun openContact(contact: Contact, bounds: Rect?)
    fun call(contact: Contact, bounds: Rect?)
    fun message(contact: Contact, bounds: Rect?)
    fun copy(text: String)
    fun openUrl(url: String, bounds: Rect?)
    fun webSearch(query: String, bounds: Rect?)
    fun requestContactsPermission()
    /** Starts listening, or stops and uses what was heard so far. */
    fun toggleListening()
    fun openSettings()

    /** Runs an assistant command (or copies an inline answer). */
    fun runCommand(command: Command, contact: Contact?, bounds: Rect?)
    fun requestLocationPermission()
}

/** Image loading for rows, backed by the in-memory caches in the repositories. */
interface ImageSource {
    fun cachedAppIcon(entry: AppEntry): ImageBitmap?
    suspend fun appIcon(entry: AppEntry): ImageBitmap?

    /** Moves on when app icons start being drawn in a new style (themed icons, the theme's colours). */
    val appIconVersion: StateFlow<Int>

    fun cachedPhoto(uri: Uri): ImageBitmap?
    suspend fun photo(uri: Uri): ImageBitmap?
    fun cachedWebImage(url: String): ImageBitmap?
    suspend fun webImage(url: String): ImageBitmap?
}

val LocalImageSource = staticCompositionLocalOf<ImageSource> { error("ImageSource not provided") }

/** The app's own images: icons, contact photos and web images from the repositories' caches. */
class AppImageSource(private val app: FastSearchApp) : ImageSource {
    override fun cachedAppIcon(entry: AppEntry) = app.apps.cachedIcon(entry.iconKey)
    override suspend fun appIcon(entry: AppEntry) = app.apps.icon(entry)
    override val appIconVersion get() = app.apps.iconVersion
    override fun cachedPhoto(uri: Uri) = app.contacts.cachedPhoto(uri)
    override suspend fun photo(uri: Uri) = app.contacts.photo(uri)
    override fun cachedWebImage(url: String) = app.web.cachedImage(url)
    override suspend fun webImage(url: String) = app.web.image(url)
}

/** Remembers where an element sits on screen so launches can animate out of it. */
@Stable
class BoundsHolder {
    var rect: Rect? = null
}

fun Modifier.trackBounds(holder: BoundsHolder?): Modifier =
    if (holder == null) this else onGloballyPositioned { holder.rect = it.boundsInWindow() }

/** Launch options that grow the app out of [bounds] (in this view's window), like launching from a home screen. */
fun View.scaleUpFrom(bounds: Rect?): Bundle? {
    bounds ?: return null
    return ActivityOptions.makeScaleUpAnimation(
        this,
        bounds.left.roundToInt(),
        bounds.top.roundToInt(),
        bounds.width.roundToInt().coerceAtLeast(1),
        bounds.height.roundToInt().coerceAtLeast(1),
    ).toBundle()
}

/** [bounds], in this view's window, on the screen. */
fun View.onScreen(bounds: Rect?): android.graphics.Rect? {
    bounds ?: return null
    val origin = IntArray(2)
    getLocationOnScreen(origin)
    return android.graphics.Rect(
        bounds.left.roundToInt() + origin[0],
        bounds.top.roundToInt() + origin[1],
        bounds.right.roundToInt() + origin[0],
        bounds.bottom.roundToInt() + origin[1],
    )
}
