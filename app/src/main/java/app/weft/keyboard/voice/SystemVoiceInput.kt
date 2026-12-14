package app.weft.keyboard.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import app.weft.keyboard.ime.KeyboardLog

/**
 * Voice typing through whatever speech engine the user selected in system
 * settings. Nothing is bundled: audio goes only to that engine.
 *
 * Must be used from the main thread.
 *
 * A keyboard is an InputMethodService, so Android never counts it as "in use".
 * Its while-in-use microphone permission (RECORD_AUDIO) is therefore not
 * available, and the engine refuses with ErrorInsufficientPermissions even
 * when Weft holds the grant. Then Weft opens the engine's own voice screen
 * ([VoiceInputActivity]) and the engine records as itself. Live words are lost
 * on that route, since the text comes back once, at the end.
 */
class SystemVoiceInput(
    private val context: Context,
    private val listener: Listener,
) {
    /** What the keyboard hears back from the speech engine. */
    interface Listener {
        /** Listening started or ended, for the mic key and the status in the strip. */
        fun onListeningChanged(listening: Boolean)
        /** The words recognized so far; replaced as the engine refines them. */
        fun onPartial(text: String)
        /** The finished text for what was said. */
        fun onFinal(text: String)
        /**
         * The finished text from the engine's own voice screen. It arrives while another
         * window has the focus, so it is kept for the field rather than typed at once.
         */
        fun onScreenFinal(text: String)
        /** The engine gave up; [error] is one of SpeechRecognizer's ERROR_ codes. */
        fun onError(error: Int)
    }

    private var recognizer: SpeechRecognizer? = null

    /** The engine's own voice screen is open instead, and will hand back the words. */
    private var dialogOpen = false

    /** Favours the engine needs again when the voice screen is opened instead. */
    private var preferOffline = false
    private var search = false

    /** False on devices with no speech engine installed (common on de-Googled ROMs). */
    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    val hasPermission: Boolean
        get() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    val isListening: Boolean
        get() = recognizer != null || dialogOpen

    /**
     * The engine's own voice screen is open. The keyboard hides while it shows, which is
     * not the end of the dictation: the words come back when the screen closes.
     */
    val isOnEngineScreen: Boolean
        get() = dialogOpen

    /**
     * @param preferOffline ask the user's chosen engine to recognize on the phone
     *   (RecognizerIntent.EXTRA_PREFER_OFFLINE). It's a request: engines without
     *   offline support ignore it. Weft never switches to a different engine.
     * @param search the field is a search box: ask for search-style recognition,
     *   which engines may tune for short queries.
     *
     * Weft doesn't ask for formatting (EXTRA_ENABLE_FORMATTING): it adds
     * punctuation and capitals itself (VoiceText), so plain text is ideal and
     * engines that format anyway work too. It does ask engines not to show a
     * trailing period in live results, so the preview doesn't flicker.
     */
    fun start(preferOffline: Boolean = false, search: Boolean = false) {
        stop()
        this.preferOffline = preferOffline
        this.search = search
        // A keyboard is only a bound service, so Android refuses it the "while in use"
        // RECORD_AUDIO the engine needs. This keeps the app in the foreground for as long
        // as the engine records on its behalf.
        VoiceMicService.start(context)
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        r.setRecognitionListener(callbacks)
        recognizer = r

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                if (search) RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH else RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            .putExtra(RecognizerIntent.EXTRA_HIDE_PARTIAL_TRAILING_PUNCTUATION, true)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)

        listener.onListeningChanged(true)
        r.startListening(intent)
    }

    /** Ends listening; the engine still delivers final results for what was heard. */
    fun finish() {
        recognizer?.stopListening()
    }

    /** Stops at once and discards anything not yet delivered (the keyboard was put away). */
    fun stop() {
        // Before the early return: the service must end even when nothing was listening.
        VoiceMicService.stop(context)
        dialogOpen = false
        VoiceHandoff.cancel()
        val r = recognizer ?: return
        recognizer = null
        r.cancel()
        r.destroy()
        listener.onListeningChanged(false)
    }

    // --- The engine's own voice screen -------------------------------------------------

    /**
     * Android refused the microphone to this keyboard (the engine records on the
     * keyboard's behalf, and a keyboard is never "in use"). Opens the engine's own
     * voice screen instead, where the engine records with its own permission.
     *
     * @return true when the screen opened, so the refusal is not reported.
     */
    private fun openEngineDialog(): Boolean {
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        dialogOpen = true
        VoiceHandoff.connect(this)
        val opened = VoiceInputActivity.launch(context, preferOffline = preferOffline, search = search)
        KeyboardLog.note(if (opened) "mic refused to the engine: voice screen opened" else "mic refused to the engine: voice screen couldn't open")
        if (!opened) {
            dialogOpen = false
            VoiceHandoff.cancel()
        }
        return opened
    }

    /** The engine's voice screen found words; called on the main thread. */
    internal fun onDialogText(text: String) {
        if (!dialogOpen) {
            KeyboardLog.note("voice screen words ignored: dictation was already stopped")
            return
        }
        dialogOpen = false
        listener.onScreenFinal(text)
        listener.onListeningChanged(false)
    }

    /** The engine's voice screen closed without words; called on the main thread. */
    internal fun onDialogClosed() {
        KeyboardLog.note("voice screen closed without words")
        if (!dialogOpen) return
        dialogOpen = false
        listener.onListeningChanged(false)
    }

    private val callbacks = object : RecognitionListener {
        override fun onPartialResults(partialResults: Bundle) {
            bestResult(partialResults)?.let(listener::onPartial)
        }

        override fun onResults(results: Bundle) {
            listener.onFinal(bestResult(results).orEmpty())
            stop()
        }

        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && openEngineDialog()) return
            listener.onError(error)
            stop()
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    /** The engine's first (most likely) transcription, or null if it is empty. */
    private fun bestResult(bundle: Bundle): String? =
        bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.takeIf { it.isNotBlank() }
}
