package rocks.pkb.plektra.pinyin

import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import rocks.pkb.plektra.SettingsManager
import rocks.pkb.plektra.core.InputContextState
import rocks.pkb.plektra.inputmethod.DeviceSpecific
import rocks.pkb.plektra.inputmethod.PhysicalKeyboardInputMethodService

/** With Shift/Alt swapped, a real text field must never see the physical Alt key. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SwapShiftAltBackspaceTest {
    private lateinit var service: PhysicalKeyboardInputMethodService
    private lateinit var editor: EditText

    @Before fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        SettingsManager.getPreferences(context).edit().clear().commit()
        DeviceSpecific.clearTestOverrides()
        SettingsManager.setSwapShiftAlt(context, true)
        service = Robolectric.buildService(PhysicalKeyboardInputMethodService::class.java).create().get()
        val activity = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        editor = EditText(activity).apply { inputType = InputType.TYPE_CLASS_TEXT }
        activity.setContentView(editor, ViewGroup.LayoutParams(1000, 200))
        editor.requestFocus()
        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT; packageName = "plektra.test" }
        val real = editor.onCreateInputConnection(info)
        val connection = object : android.view.inputmethod.InputConnectionWrapper(real, true) {
            override fun sendKeyEvent(event: KeyEvent): Boolean = editor.dispatchKeyEvent(event).let { true }
        }
        field("mInputConnection", connection as InputConnection)
        field("mStartedInputConnection", connection)
        field("mInputEditorInfo", info)
        field("isInputViewActive", true)
        field("inputContextState", InputContextState.fromEditorInfo(info))
        editor.setText("hello world")
        editor.setSelection(editor.length())
    }

    @After fun tearDown() { service.onDestroy() }

    private fun field(name: String, value: Any?) {
        var cls: Class<*>? = service.javaClass
        while (cls != null) {
            try { cls.getDeclaredField(name).apply { isAccessible = true }.set(service, value); return }
            catch (_: NoSuchFieldException) { cls = cls.superclass }
        }
        error(name)
    }

    /** Like Android: the app gets the original event when the IME does not handle it. */
    private fun press(action: Int, key: Int, meta: Int = 0): Boolean {
        val event = KeyEvent(1000L, 1100L, action, key, 0, meta)
        val handled = if (action == KeyEvent.ACTION_DOWN) service.onKeyDown(key, event) else service.onKeyUp(key, event)
        if (!handled) editor.dispatchKeyEvent(event)
        return handled
    }

    private fun tap(key: Int, meta: Int = 0) {
        press(KeyEvent.ACTION_DOWN, key, meta)
        press(KeyEvent.ACTION_UP, key, meta)
    }

    @Test fun backspaceAfterTappingPhysicalAltDeletesOneCharacter() {
        tap(KeyEvent.KEYCODE_ALT_LEFT)
        tap(KeyEvent.KEYCODE_DEL)
        assertEquals("hello worl", editor.text.toString())
    }

    @Test fun backspaceWhileHoldingPhysicalAltDeletesOneCharacter() {
        val alt = KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        press(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ALT_LEFT, alt)
        tap(KeyEvent.KEYCODE_DEL, alt)
        press(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals("hello worl", editor.text.toString())
    }

    @Test fun withoutSwapNothingIsRerouted() {
        SettingsManager.setSwapShiftAlt(RuntimeEnvironment.getApplication(), false)
        assertFalse(press(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT))
        assertFalse(press(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT))
        SettingsManager.setSwapShiftAlt(RuntimeEnvironment.getApplication(), true)
        assertTrue(press(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ALT_LEFT))
        assertTrue(press(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ALT_LEFT))
    }
}
