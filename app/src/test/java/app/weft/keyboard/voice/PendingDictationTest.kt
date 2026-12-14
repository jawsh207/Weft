package app.weft.keyboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Checks that words from the engine's voice screen reach only the field they were spoken for:
 * they wait while windows without a text field have focus, are typed when the field returns,
 * and are dropped if the person moves to a different field.
 */
class PendingDictationTest {

    @Test
    fun waitsThroughWindowsWithNoTextField() {
        val pending = PendingDictation()
        pending.hold("hello there", "com.example.chat", 7)
        assertNull(pending.takeFor("app.weft.keyboard", 0, isTextField = false))
        assertNull(pending.takeFor("app.distillery.stt", 0, isTextField = false))
        assertTrue(pending.isWaiting)
        assertEquals("hello there", pending.takeFor("com.example.chat", 7, isTextField = true))
        assertFalse(pending.isWaiting)
    }

    @Test
    fun typedOnlyOnce() {
        val pending = PendingDictation()
        pending.hold("hi", "com.example.chat", 7)
        assertEquals("hi", pending.takeFor("com.example.chat", 7, isTextField = true))
        assertNull(pending.takeFor("com.example.chat", 7, isTextField = true))
    }

    @Test
    fun droppedWhenADifferentFieldGetsFocus() {
        val pending = PendingDictation()
        pending.hold("hi", "com.example.chat", 7)
        assertNull(pending.takeFor("com.example.chat", 8, isTextField = true))
        assertFalse(pending.isWaiting)
        pending.hold("hi", "com.example.chat", 7)
        assertNull(pending.takeFor("com.example.mail", 7, isTextField = true))
        assertFalse(pending.isWaiting)
    }

    @Test
    fun emptyWordsAreNotHeld() {
        val pending = PendingDictation()
        pending.hold("", "com.example.chat", 7)
        assertFalse(pending.isWaiting)
    }

    @Test
    fun clearForgets() {
        val pending = PendingDictation()
        pending.hold("hi", "com.example.chat", 7)
        pending.clear()
        assertNull(pending.takeFor("com.example.chat", 7, isTextField = true))
    }
}
