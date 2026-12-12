package app.weft.keyboard.voice

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.lang.ref.WeakReference

/**
 * The speech engine's own voice screen, shown for the keyboard.
 *
 * A keyboard is an InputMethodService, so Android never counts it as "in use".
 * A while-in-use microphone permission (RECORD_AUDIO) stays out of reach, and
 * the engine answers ErrorInsufficientPermissions even when Weft holds the
 * grant. No keyboard can change that; only a screen that the user sees can.
 *
 * So Weft opens the engine's voice screen (the RECOGNIZE_SPEECH activity) and
 * the engine records as itself, in a window of its own. This activity is the
 * small, invisible step in between: it opens that screen, waits for the words
 * and hands them to [VoiceHandoff], which the waiting [SystemVoiceInput] reads.
 */
class VoiceInputActivity : ComponentActivity() {

    /** Whether the outcome was passed on, so [onDestroy] does not do it twice. */
    private var delivered = false
    /** The engine's package had no voice screen, so the second try was the open one. */
    private var retried = false

    private val voiceScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        delivered = true
        val text = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (result.resultCode == RESULT_OK && !text.isNullOrEmpty()) {
            VoiceHandoff.deliver(text)
        } else {
            VoiceHandoff.deliverNothing()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VoiceHandoff.attach(this)
        // After the window is up: an activity cannot start another one while it is being created.
        window.decorView.post { openVoiceScreen() }
    }

    override fun onDestroy() {
        if (!delivered) {
            delivered = true
            VoiceHandoff.deliverNothing()
        }
        VoiceHandoff.detach(this)
        super.onDestroy()
    }

    /** Opens the engine's voice screen; on a second try, whichever app offers one. */
    private fun openVoiceScreen() {
        if (isFinishing) return
        try {
            voiceScreen.launch(voiceIntent(defaultEnginePackage()))
        } catch (_: ActivityNotFoundException) {
            if (retried) {
                closeWithNothing()
                return
            }
            // The engine has no voice screen of its own: ask whichever app offers one.
            retried = true
            try {
                voiceScreen.launch(voiceIntent(null))
            } catch (_: ActivityNotFoundException) {
                closeWithNothing()
            }
        }
    }

    /** No voice input could be shown: tell the keyboard and go. */
    private fun closeWithNothing() {
        delivered = true
        VoiceHandoff.deliverNothing()
        finish()
    }

    /** The request the engine's voice screen expects, for [engine] or for any app that answers. */
    private fun voiceIntent(engine: String?): Intent {
        val model = if (intent?.getBooleanExtra(EXTRA_SEARCH, false) == true) {
            RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH
        } else {
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        }
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, model)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            .putExtra(
                RecognizerIntent.EXTRA_PREFER_OFFLINE,
                intent?.getBooleanExtra(EXTRA_PREFER_OFFLINE, false) == true,
            )
        return if (engine != null) Intent(request).setPackage(engine) else request
    }

    /** The package of the speech engine chosen in the phone's settings, if it is known. */
    private fun defaultEnginePackage(): String? {
        // Android keeps this setting out of the public API, so read it by name and ignore a
        // refusal. A phone with one engine needs no setting: that engine is the one.
        val setting = runCatching {
            Settings.Secure.getString(contentResolver, ENGINE_SETTING)
        }.getOrNull()
        ComponentName.unflattenFromString(setting ?: "")?.packageName?.let { return it }
        return onlyRecognitionService()
    }

    /** The package of the only app that offers speech recognition, or null if none or several. */
    private fun onlyRecognitionService(): String? = runCatching {
        packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
            .mapNotNull { it.serviceInfo?.packageName }
            .distinct()
            .singleOrNull()
    }.getOrNull()

    companion object {
        /** Where Android keeps the chosen engine's component name (not in the public API). */
        private const val ENGINE_SETTING = "voice_recognition_service"
        private const val EXTRA_PREFER_OFFLINE = "app.weft.keyboard.extra.PREFER_OFFLINE"
        private const val EXTRA_SEARCH = "app.weft.keyboard.extra.SEARCH"

        /** Opens the engine's voice screen from the keyboard. */
        fun launch(context: Context, preferOffline: Boolean, search: Boolean): Boolean {
            val intent = Intent(context, VoiceInputActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_PREFER_OFFLINE, preferOffline)
                putExtra(EXTRA_SEARCH, search)
            }
            return runCatching { context.startActivity(intent) }.isSuccess
        }
    }
}

/**
 * What the voice screen found, passed from [VoiceInputActivity] to the
 * [SystemVoiceInput] that asked. Both live in Weft's process, and the activity
 * calls these on the main thread.
 */
internal object VoiceHandoff {

    /** The input waiting for words, or null when no voice screen is open. */
    private var waiting: SystemVoiceInput? = null

    /** The voice screen on show, so it can be closed when the keyboard is put away. */
    private var screen: WeakReference<VoiceInputActivity>? = null

    /** [voice] now waits for the engine's screen. */
    fun connect(voice: SystemVoiceInput) {
        waiting = voice
    }

    fun attach(activity: VoiceInputActivity) {
        screen = WeakReference(activity)
    }

    fun detach(activity: VoiceInputActivity) {
        if (screen?.get() === activity) screen = null
    }

    /** The engine heard something. */
    fun deliver(text: String) {
        val voice = waiting ?: return
        waiting = null
        voice.onDialogText(text)
    }

    /** The user cancelled, or the engine closed without words. */
    fun deliverNothing() {
        val voice = waiting ?: return
        waiting = null
        voice.onDialogClosed()
    }

    /** Closes the voice screen if it is open; the keyboard is going away. */
    fun cancel() {
        waiting = null
        screen?.get()?.finish()
        screen = null
    }
}
