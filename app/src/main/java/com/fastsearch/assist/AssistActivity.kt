package com.fastsearch.assist

import android.Manifest
import android.app.KeyguardManager
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.bestassistant.language.AppLanguage
import com.bestassistant.listen.ListenState
import com.bestassistant.listen.VoiceInput
import com.bestassistant.media.MusicPause
import com.bestassistant.wake.WakeControl
import com.fastsearch.data.SpeechMode
import com.fastsearch.R
import com.fastsearch.assist.ui.AppImageSource
import com.fastsearch.assist.ui.LocalImageSource
import com.fastsearch.assist.ui.SearchScreen
import com.fastsearch.assist.ui.onScreen
import com.fastsearch.assist.ui.scaleUpFrom
import com.fastsearch.data.AppEntry
import com.fastsearch.fastSearch
import com.fastsearch.settings.SettingsActivity
import com.fastsearch.ui.theme.FastSearchTheme
import com.fastsearch.ui.theme.isDarkTheme
import java.util.function.Consumer
import kotlin.math.roundToInt
import kotlin.reflect.KMutableProperty0
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Rect as ComposeRect

/**
 * The assistant overlay. Started by the system for ACTION_ASSIST (long-press home, power-button
 * hold or corner swipe, depending on the device), and also by the Quick Settings tile, the
 * launcher shortcut and the text-selection "FastSearch" action.
 *
 * It's a translucent, self-dismissing window: it finishes as soon as it is no longer visible,
 * so every invocation starts fresh with the keyboard up. What's heard, said and run is the
 * [VoiceSession]'s; this is the window, its permission prompts, and the apps it opens.
 */
class AssistActivity : ComponentActivity(), VoiceSession.Overlay {

    private val viewModel: SearchViewModel by viewModels { SearchViewModel.Factory }
    private val textState = TextFieldState()

    private var session by mutableIntStateOf(0)
    private var dismissSignal by mutableIntStateOf(0)
    private var systemBlurEnabled by mutableStateOf(false)

    private var blurListener: Consumer<Boolean>? = null
    private var blurApplied = false
    private var lastRevealProgress = 0f
    private var lastBlurRadius = -1
    private val maxBlurRadiusPx by lazy { (BLUR_RADIUS_DP * resources.displayMetrics.density).roundToInt() }

    /** True while another activity is open for a result; stops the overlay finishing itself. */
    private var awaitingResult = false

    /** True once a request or a tap opened another app over the overlay: what's said about it goes on. */
    private var openedApp = false

    private var listen by mutableStateOf<ListenState>(ListenState.Idle)

    override val canListen by lazy { SpeechRecognizer.isRecognitionAvailable(this) }

    private val voice by lazy {
        VoiceInput(
            context = this,
            onState = { listen = it },
            onPartial = { voiceSession.onPartial(it) },
            onFinal = { voiceSession.onSpoken(it) },
            onNothing = { voiceSession.onNothingHeard(it) },
        )
    }

    /** Music that was playing is paused while listening, and resumed once the request is handled. */
    private val music by lazy { MusicPause(this, fastSearch.media) }

    /** What was heard, the question asked back, and running what was asked for. */
    private val voiceSession by lazy {
        val assistant = AppAssistant(fastSearch, music) { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        VoiceSession(this, assistant, viewModel.question, lifecycleScope)
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        awaitingResult = false
        if (granted) voiceSession.startListening() else toast(R.string.error_mic_permission)
    }

    /** Contacts or location, asked for from a card on screen. */
    private val accessPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        awaitingResult = false
        viewModel.refreshPermissions()
    }

    /** A command waiting for the permissions it asked for ("remember where I parked" needs location); runs either way. */
    private var afterPermissions: (() -> Unit)? = null

    private val commandPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        awaitingResult = false
        viewModel.refreshPermissions()
        afterPermissions?.invoke()
        afterPermissions = null
    }

    private val imageSource by lazy { AppImageSource(fastSearch) }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        suppressWindowAnimations()
        window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            systemBlurEnabled = windowManager.isCrossWindowBlurEnabled
        }
        applyIntent(intent)
        fastSearch.speaker.stop()
        if (fastSearch.preferences.settings.value.speech != SpeechMode.OFF) fastSearch.speaker.warmUp()
        // The overlay owns the microphone while it's open; also (re)start the wake word if it's on.
        WakeControl.overlayOpen.value = true
        WakeControl.sync(this)
        listenOnOpen(intent)

        setContent {
            val settings by fastSearch.preferences.settings.collectAsStateWithLifecycle()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val dark = isDarkTheme(settings.theme)
            val blurActive = settings.blurBackground && systemBlurEnabled

            LaunchedEffect(dark) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            LaunchedEffect(blurActive) { setBlurEnabled(blurActive) }
            LaunchedEffect(state) { voiceSession.onState(state) }
            LaunchedEffect(Unit) {
                // Typing while it listens means the user chose the keyboard: stop listening.
                snapshotFlow { textState.text.toString() }.collect { voiceSession.onTyped(it) }
            }

            FastSearchTheme(darkTheme = dark, dynamicColor = settings.dynamicColor) {
                CompositionLocalProvider(LocalImageSource provides imageSource) {
                    SearchScreen(
                        state = state,
                        textState = textState,
                        session = session,
                        dismissSignal = dismissSignal,
                        darkTheme = dark,
                        blurActive = blurActive,
                        voiceAvailable = canListen,
                        listen = listen,
                        onQueryChange = viewModel::onQueryChange,
                        onRevealProgress = ::onRevealProgress,
                        onLeave = voiceSession::left,
                        onDismissed = ::finishSilently,
                        onSubmit = { hit, bounds -> voiceSession.perform(hit, bounds) },
                        actions = voiceSession,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A new request interrupts whatever was still being said, and a routine still running.
        fastSearch.routineRunner.cancel()
        fastSearch.speaker.stop()
        setIntent(intent)
        applyIntent(intent)
        session++
        openedApp = false
        WakeControl.overlayOpen.value = true
        listenOnOpen(intent)
    }

    override fun onStart() {
        super.onStart()
        // PocketLauncher's hidden apps, names and shortcuts: read again, and followed while the overlay shows.
        fastSearch.launcher.watch()
    }

    override fun onResume() {
        super.onResume()
        openedApp = false
        viewModel.refreshPermissions()
    }

    /** Home or recents: stop talking straight away. Also called when an app is opened from here, which isn't leaving. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!openedApp && !awaitingResult) voiceSession.left()
    }

    override fun onStop() {
        super.onStop()
        fastSearch.launcher.unwatch()
        // Covered by something else. A screen that timed out isn't: an answer may still be listened to.
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        if (!isChangingConfigurations && !awaitingResult && !isFinishing && !openedApp && screenOn) voiceSession.left()
        // An assistant shouldn't linger in the background: once something covers it, it's done.
        if (!isChangingConfigurations && !awaitingResult && !isFinishing) finishSilently()
    }

    override fun onDestroy() {
        voice.cancel()
        music.resume()
        voiceSession.close()
        if (!isChangingConfigurations) WakeControl.overlayOpen.value = false
        super.onDestroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = Consumer<Boolean> { enabled -> systemBlurEnabled = enabled }
            windowManager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
            blurListener = listener
        }
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { windowManager.removeCrossWindowBlurEnabledListener(it) }
            blurListener = null
        }
        super.onDetachedFromWindow()
    }

    /** Prefills the query from "Search with FastSearch" text selection or a search intent. */
    private fun applyIntent(intent: Intent?) {
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            ?: intent?.getStringExtra(SearchManager.QUERY)
        if (text.isNullOrBlank()) textState.clearText() else textState.setTextAndPlaceCursorAtEnd(text.trim().take(MAX_PREFILL))
    }

    // region Window effects

    private fun suppressWindowAnimations() {
        // The content animates itself; a window animation on top would double up the motion.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun finishSilently() {
        voice.cancel()
        music.resume()
        WakeControl.overlayOpen.value = false
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun setBlurEnabled(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        blurApplied = enabled
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            lastBlurRadius = -1
            applyBlur(lastRevealProgress)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }

    /** Called every frame of the reveal animation; the background blur tracks the scrim. */
    private fun onRevealProgress(progress: Float) {
        lastRevealProgress = progress
        applyBlur(progress)
    }

    private fun applyBlur(progress: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !blurApplied) return
        val radius = (progress * maxBlurRadiusPx).roundToInt()
        if (radius == lastBlurRadius) return
        lastBlurRadius = radius
        window.attributes = window.attributes.apply { blurBehindRadius = radius }
    }

    // endregion

    // region For the voice session: the search bar, the microphone, permission prompts, starting apps

    override val text: String get() = textState.text.toString()
    override fun showHeard(text: String) = textState.setTextAndPlaceCursorAtEnd(text)
    override val listening: Boolean get() = voice.isActive
    override fun startRecognizer() = voice.start(AppLanguage.locale)
    override fun stopRecognizer() = voice.stop()
    override fun cancelRecognizer() = voice.cancel()
    override fun close() { dismissSignal++ }
    override val closing: Boolean get() = isFinishing
    override val gone: Boolean get() = isDestroyed
    override fun hasMicrophone() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun askForMicrophone() {
        awaitingResult = true
        micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    override fun askFor(permissions: List<String>, then: () -> Unit) {
        afterPermissions = then
        awaitingResult = true
        commandPermissions.launch(permissions.toTypedArray())
    }

    /** Listens straight away when the wake word opened it; heard on the lock screen, once the user has unlocked. */
    private fun listenOnOpen(intent: Intent?) {
        val woke = intent?.action == ACTION_WAKE
        if (woke) {
            showOverLockScreen()
            if (isLocked()) return // listening starts once the user has unlocked
        }
        voiceSession.listenOnOpen(woke)
    }

    private fun isLocked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** A wake word heard on the lock screen: light up, and ask to unlock before listening. */
    private fun showOverLockScreen() {
        if (!isLocked()) return
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    setShowWhenLocked(false)
                    voiceSession.startListening()
                }

                override fun onDismissCancelled() = finishSilently()
                override fun onDismissError() = finishSilently()
            },
        )
    }

    override fun requestContactsPermission() = askForAccess(Manifest.permission.READ_CONTACTS, fastSearch.preferences::askedForContacts)
    override fun requestLocationPermission() = askForAccess(Manifest.permission.ACCESS_COARSE_LOCATION, fastSearch.preferences::askedForLocation)

    /** Asks for [permission]; denied twice, the system won't ask again, so the app's permission page opens instead. */
    private fun askForAccess(permission: String, asked: KMutableProperty0<Boolean>) {
        if (asked.get() && !shouldShowRequestPermissionRationale(permission)) {
            start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)), null)
        } else {
            asked.set(true)
            awaitingResult = true
            accessPermission.launch(permission)
        }
    }

    /** Starts the first intent some app can handle; true when one started. */
    override fun startFirst(intents: List<Intent>, bounds: ComposeRect?): Boolean {
        for (intent in intents) {
            try {
                open(intent, bounds)
                return true
            } catch (_: ActivityNotFoundException) {
                // try the next, more generic screen
            } catch (_: SecurityException) {
                // some OEM builds protect specific screens
            }
        }
        return false
    }

    private fun open(intent: Intent, bounds: ComposeRect?) {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), window.decorView.scaleUpFrom(bounds))
        openedApp = true
    }

    override fun openApp(entry: AppEntry, bounds: ComposeRect?) {
        haptic()
        viewModel.recordLaunch(entry)
        val shortcut = entry.shortcut
        if (shortcut != null) {
            // Only the home app may open another app's shortcuts, so PocketLauncher opens it, from an intent it gives.
            openedApp = true
            lifecycleScope.launch {
                if (!fastSearch.launcher.open(shortcut)) {
                    openedApp = false
                    toast(R.string.error_launch)
                }
            }
            return
        }
        openedApp = fastSearch.apps.launch(entry, window.decorView.onScreen(bounds), window.decorView.scaleUpFrom(bounds))
        if (!openedApp) toast(R.string.error_launch)
    }

    override fun openAppInfo(entry: AppEntry, bounds: ComposeRect?) {
        openedApp = fastSearch.apps.openAppInfo(entry, window.decorView.onScreen(bounds))
        if (!openedApp) toast(R.string.error_launch)
    }

    override fun copyText(text: String) {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(getString(R.string.clip_label), text))
        haptic()
        // Android 13+ shows its own clipboard confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(R.string.copied)
    }

    override fun openSettings() = start(Intent(this, SettingsActivity::class.java), null)

    override fun start(intent: Intent, bounds: ComposeRect?) {
        haptic()
        try {
            open(intent, bounds)
        } catch (_: ActivityNotFoundException) {
            toast(R.string.error_no_app)
        } catch (_: SecurityException) {
            toast(R.string.error_launch)
        }
    }

    override fun haptic() {
        val feedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        window.decorView.performHapticFeedback(feedback)
    }

    override fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    // Shown with the application context so it survives the overlay closing right after.
    override fun toastText(message: String) = Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()

    // endregion

    companion object {
        /** Started by the wake-word service: listen straight away. */
        const val ACTION_WAKE = "com.bestassistant.action.WAKE"

        private const val BLUR_RADIUS_DP = 28
        private const val MAX_PREFILL = 200
    }
}
