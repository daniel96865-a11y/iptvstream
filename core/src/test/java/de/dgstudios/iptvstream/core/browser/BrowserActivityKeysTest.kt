package de.dgstudios.iptvstream.core.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock

/** Fernbedienung im TV-Browser: Tasten aus allen Quellen bewegen den Zeiger, OK klickt bzw. öffnet die Tastatur. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class BrowserActivityKeysTest {
    private fun launch(url: String? = "http://192.168.1.20:8080/", showHelp: Boolean = false): BrowserActivity {
        val app = RuntimeEnvironment.getApplication()
        BrowserSession.clear(app)
        BrowserHolder.discard()
        app.getSharedPreferences(BrowserPrefs.FILE, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(BrowserKeyHelp.PREF, !showHelp).commit()
        val i = Intent(app, BrowserActivity::class.java).putExtra(BrowserActivity.EXTRA_TV, true)
        if (url != null) i.data = Uri.parse(url)
        val a = Robolectric.buildActivity(BrowserActivity::class.java, i).setup().get()
        ShadowLooper.idleMainLooper()
        return a
    }

    @After
    fun tearDown() = BrowserHolder.discard()

    private fun key(action: Int, code: Int, repeat: Int = 0, source: Int = InputDevice.SOURCE_DPAD): KeyEvent {
        val t = SystemClock.uptimeMillis()
        return KeyEvent(t, t, action, code, repeat, 0, -1, 0, 0, source)
    }

    private fun press(a: BrowserActivity, code: Int, source: Int = InputDevice.SOURCE_DPAD) {
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, code, source = source))
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, code, source = source))
        ShadowLooper.idleMainLooper()
    }

    /** Bewusst in die Adressleiste: Menü-Taste. */
    private fun goToAddressBar(a: BrowserActivity) {
        press(a, KeyEvent.KEYCODE_MENU)
    }

    @Test
    fun arrowsMoveCursorFromAnySource() {
        val a = launch()
        val (x0, y0) = a.cursorPosition()
        press(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        val (x1, _) = a.cursorPosition()
        assertTrue("rechts: $x0 -> $x1", x1 > x0)
        // HDMI-CEC / Tastatur-Quelle
        press(a, KeyEvent.KEYCODE_DPAD_DOWN, source = InputDevice.SOURCE_KEYBOARD)
        val (_, y1) = a.cursorPosition()
        assertTrue("runter: $y0 -> $y1", y1 > y0)
        press(a, KeyEvent.KEYCODE_DPAD_LEFT, source = InputDevice.SOURCE_UNKNOWN)
        assertTrue(a.cursorPosition().first < x1)
    }

    @Test
    fun upOnlyEventsFromCecStillMove() {
        val a = launch()
        val x0 = a.cursorPosition().first
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT, source = InputDevice.SOURCE_KEYBOARD))
        assertTrue(a.cursorPosition().first > x0)
        // und genau einmal pro normalem Druck (kein Doppelschritt beim Loslassen)
        val x1 = a.cursorPosition().first
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        val x2 = a.cursorPosition().first
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertTrue(x2 > x1)
        assertEquals(x2, a.cursorPosition().first, 0.01f)
    }

    @Test
    fun okVariantsClickAtCursor() {
        val a = launch()
        var n = a.lastTapForTest
        for (k in listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A)) {
            press(a, k)
            assertEquals("Klick mit $k", ++n, a.lastTapForTest)
        }
        // nur „losgelassen“ (CEC)
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(++n, a.lastTapForTest)
        // Halten klickt nicht mehrfach
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, repeat = 1))
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(++n, a.lastTapForTest)
    }

    @Test
    fun okOnAddressOpensKeyboard() {
        val a = launch(url = null) // Startseite, Fokus in der Adressleiste
        assertTrue(a.addressField().isFocused)
        val imm = a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(a.addressField().windowToken, 0)
        press(a, KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue("Tastatur offen", shadowOf(imm).isSoftInputVisible)
    }

    @Test
    fun enterOnAddressLoadsPage() {
        val a = launch(url = null)
        val field = a.addressField() as android.widget.EditText
        field.setText("https://example.com/")
        val imm = a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(field.windowToken, 0)
        press(a, KeyEvent.KEYCODE_ENTER, source = InputDevice.SOURCE_KEYBOARD)
        assertEquals("https://example.com/", field.text.toString())
        assertFalse("Enter lädt, öffnet nicht die Tastatur", shadowOf(imm).isSoftInputVisible)
        assertFalse("nach dem Laden ist die Leiste wieder versteckt", a.isBarVisible())
        assertFalse(field.isFocused)
    }

    @Test
    fun upOnlyOkOnAddressOpensKeyboard() {
        val a = launch(url = null)
        val imm = a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(a.addressField().windowToken, 0)
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, source = InputDevice.SOURCE_KEYBOARD))
        ShadowLooper.idleMainLooper()
        assertTrue("OK (auch nur losgelassen) öffnet die Tastatur", shadowOf(imm).isSoftInputVisible)
    }

    @Test
    fun menuOpensAddressBarAndDownReturnsToPage() {
        val a = launch()
        goToAddressBar(a)
        assertTrue(a.addressField().isFocused)
        assertTrue(a.isBarVisible())
        val before = a.cursorPosition()
        press(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertFalse("Pfeil runter verlässt die Adresse", a.addressField().isFocused)
        assertFalse("Leiste verschwindet sofort", a.isBarVisible())
        // erst der nächste Druck bewegt den Zeiger wieder
        assertEquals(before, a.cursorPosition())
        press(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(a.cursorPosition().second > before.second)
    }

    @Test
    fun closeButtonReachableAndClickableWithUpOnlyOk() {
        val a = launch()
        goToAddressBar(a)
        a.closeButton().requestFocus()
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, source = InputDevice.SOURCE_KEYBOARD))
        assertTrue(a.isFinishing)
    }

    @Test
    fun shortUpAtTopDoesNotEnterAddressBar() {
        val a = launch()
        a.placeCursorAtTopForTest()
        a.hideBarForTest()
        press(a, KeyEvent.KEYCODE_DPAD_UP)
        assertFalse("kurzes Pfeil hoch darf nicht in die Adresse", a.addressField().isFocused)
        assertFalse("TV-Leiste bleibt versteckt", a.isBarVisible())
    }

    @Test
    fun longUpFromAnywhereOpensAddressBar() {
        val a = launch()
        assertFalse(a.isBarVisible() || a.addressField().isFocused)
        // Tastenwiederholung scrollt, öffnet aber nicht vor Ablauf der Haltezeit.
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, repeat = 0))
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, repeat = 3))
        ShadowSystemClock.advanceBy(400, TimeUnit.MILLISECONDS)
        ShadowLooper.idleMainLooper()
        assertFalse("Wiederholen vor 800 ms öffnet nicht", a.addressField().isFocused)
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, repeat = 8))
        ShadowSystemClock.advanceBy(AddressBarHold.LONG_MS - 400 + 50, TimeUnit.MILLISECONDS)
        ShadowLooper.idleMainLooper()
        assertTrue("langes Pfeil hoch öffnet die Adresse", a.addressField().isFocused)
        assertTrue(a.isBarVisible())
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP))
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun menuOpensAddressBarEvenWhenHidden() {
        val a = launch()
        a.hideBarForTest()
        press(a, KeyEvent.KEYCODE_MENU)
        assertTrue("Menü öffnet die Adresse", a.addressField().isFocused)
        assertTrue(a.isBarVisible())
    }

    @Test
    fun backFromBarReturnsToPageAndBackOnPageLeavesBrowser() {
        val a = launch()
        goToAddressBar(a)
        assertTrue(a.addressField().isFocused)
        press(a, KeyEvent.KEYCODE_BACK)
        assertFalse("Zurück in der Leiste geht zur Seite", a.addressField().isFocused)
        assertFalse("Leiste verschwindet sofort", a.isBarVisible())
        assertFalse(a.isFinishing)
        press(a, KeyEvent.KEYCODE_BACK)
        assertFalse("Zurück bei versteckter Leiste öffnet nicht die Adresse", a.addressField().isFocused)
        // Falls die WebView schon Verlauf hat, geht Zurück darin zurück und schließt nicht.
        val start = launch(url = null)
        press(start, KeyEvent.KEYCODE_BACK)
        assertTrue("auf der Startseite schließt Zurück den Browser", start.isFinishing)
    }

    @Test
    fun rightFromAddressMovesToNextToolbarButton() {
        val a = launch()
        a.hideBarForTest()
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU))
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MENU))
        ShadowLooper.idleMainLooper()
        assertTrue("Menü setzt den Fokus ins Adressfeld", a.addressField().isFocused)
        assertTrue(a.isBarVisible())
        press(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue("rechts verlässt das Adressfeld", !a.addressField().isFocused)
        assertTrue("rechts vom Adressfeld liegt das Menü", a.menuButton().isFocused)
        assertTrue(a.isBarVisible())
        press(a, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue("zurück ins Adressfeld", a.addressField().isFocused)
        press(a, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue("links vom Adressfeld liegt Neu laden", a.reloadButton().isFocused)
        assertTrue(a.isBarVisible())
    }


    private fun holdUpUntilOpen(a: BrowserActivity) {
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, repeat = 0))
        ShadowSystemClock.advanceBy(AddressBarHold.LONG_MS + 50, TimeUnit.MILLISECONDS)
        ShadowLooper.idleMainLooper()
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP))
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun longUpOpensBarWithCursorOff() {
        val a = launch()
        a.setCursorEnabledForTest(false)
        assertFalse(a.isCursorEnabled())
        assertFalse(a.isBarVisible() || a.addressField().isFocused)
        val before = a.webKeyEventsForTest
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, repeat = 0))
        assertTrue("ACTION_DOWN geht sofort an die Seite", a.webKeyEventsForTest > before)
        assertFalse(a.addressField().isFocused)
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, repeat = 2))
        ShadowSystemClock.advanceBy(400, TimeUnit.MILLISECONDS)
        ShadowLooper.idleMainLooper()
        assertFalse("vor 800 ms bleibt die Leiste zu", a.isBarVisible())
        ShadowSystemClock.advanceBy(AddressBarHold.LONG_MS - 400 + 50, TimeUnit.MILLISECONDS)
        ShadowLooper.idleMainLooper()
        assertTrue("ohne Zeiger öffnet langes Hoch die Adresse", a.addressField().isFocused)
        assertTrue(a.isBarVisible())
        val afterOpen = a.webKeyEventsForTest
        a.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, repeat = 12))
        a.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP))
        ShadowLooper.idleMainLooper()
        assertEquals("nach dem Öffnen keine weiteren Events an die Seite", afterOpen, a.webKeyEventsForTest)
        assertTrue(a.addressField().isFocused)
    }

    @Test
    fun longUpOpensBarOnDpadPageAndShortUpIsNotSwallowed() {
        val a = launch()
        a.enableAutoDpadForTest()
        assertFalse(a.isCursorEnabled())
        val before = a.webKeyEventsForTest
        press(a, KeyEvent.KEYCODE_DPAD_UP)
        assertFalse("kurzes Hoch auf D-Pad-Seite öffnet nicht", a.isBarVisible() || a.addressField().isFocused)
        assertTrue("kurzes Hoch geht unverzögert an die Seite", a.webKeyEventsForTest >= before + 2)
        holdUpUntilOpen(a)
        assertTrue("langes Hoch öffnet auch auf D-Pad-Seiten", a.addressField().isFocused)
        assertTrue(a.isBarVisible())
    }

    @Test
    fun barOpensAndHidesImmediatelyRepeatedlyWithAndWithoutCursor() {
        val a = launch()
        for (cursorOn in listOf(true, false)) {
            a.setCursorEnabledForTest(cursorOn)
            repeat(3) {
                holdUpUntilOpen(a)
                assertTrue("offen, Zeiger=$cursorOn", a.isBarVisible())
                assertTrue(a.addressField().isFocused)
                press(a, KeyEvent.KEYCODE_DPAD_DOWN)
                assertFalse("sofort versteckt, Zeiger=$cursorOn", a.isBarVisible())
                assertFalse(a.addressField().isFocused)
            }
            // zweiter Weg: Menü, dann Zurück
            press(a, KeyEvent.KEYCODE_MENU)
            assertTrue(a.isBarVisible() && a.addressField().isFocused)
            press(a, KeyEvent.KEYCODE_BACK)
            assertFalse(a.isBarVisible() || a.addressField().isFocused)
        }
    }

    @Test
    fun keyHelpOpensOnceAndClosesWithOk() {
        val a = launch(showHelp = true)
        ShadowLooper.idleMainLooper()
        assertTrue("beim ersten Öffnen sichtbar", a.isKeyHelpVisible())
        press(a, KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse(a.isKeyHelpVisible())
        a.showKeyHelpForTest()
        assertTrue(a.isKeyHelpVisible())
        press(a, KeyEvent.KEYCODE_BACK)
        assertFalse(a.isKeyHelpVisible())
        assertFalse("Zurück schließt nur die Übersicht, nicht den Browser", a.isFinishing)
    }
}
