package app.weft.keyboard.voice

/**
 * Words from the speech engine's own voice screen, held until the text field they were
 * spoken for has the keyboard again.
 *
 * When Weft opens the engine's voice screen, the words come back while another window is in
 * front: the voice screen itself, or Weft's own invisible step that opened it. Typing them at
 * that moment would send them to a window with no text field, and they would be lost. So
 * they wait here, along with which field asked, and are handed over only when that field is
 * focused again. If the person moves to a different text field instead, they are dropped
 * rather than typed somewhere they weren't meant for.
 */
class PendingDictation {

    /** The words waiting to be typed, and the field they belong to. */
    private var waiting: Waiting? = null

    /** A field is identified the way Android's EditorInfo does: the app and the field's id. */
    private data class Waiting(val text: String, val packageName: String?, val fieldId: Int)

    /** True while words are waiting for their field. */
    val isWaiting: Boolean
        get() = waiting != null

    /** Holds [text] for the field in [packageName] with [fieldId]; replaces anything older. */
    fun hold(text: String, packageName: String?, fieldId: Int) {
        waiting = if (text.isEmpty()) null else Waiting(text, packageName, fieldId)
    }

    /**
     * A window gained focus. Returns the words if it is the field they were spoken for.
     *
     * [isTextField] is false for windows with nothing to type into (the voice screen, Weft's
     * own step): the words keep waiting. A different real text field drops them.
     */
    fun takeFor(packageName: String?, fieldId: Int, isTextField: Boolean): String? {
        val held = waiting ?: return null
        if (!isTextField) return null
        waiting = null
        return if (held.packageName == packageName && held.fieldId == fieldId) held.text else null
    }

    /** Forgets the words (the keyboard is shutting down). */
    fun clear() {
        waiting = null
    }
}
