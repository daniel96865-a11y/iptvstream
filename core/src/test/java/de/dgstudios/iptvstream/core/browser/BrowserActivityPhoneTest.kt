package de.dgstudios.iptvstream.core.browser

import android.content.Intent
import android.net.Uri
import android.view.MotionEvent
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Handy-Browser: keine Tasten-Hilfe, Adressleiste nur per Überziehen am oberen Rand. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-xhdpi")
class BrowserActivityPhoneTest {
    private fun launch(url: String? = "https://example.com/", showHelp: Boolean = false): BrowserActivity {
        val app = RuntimeEnvironment.getApplication()
        BrowserSession.clear(app)
        BrowserHolder.discard()
        app.getSharedPreferences(BrowserPrefs.FILE, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(BrowserKeyHelp.PREF, !showHelp).commit()
        val i = Intent(app, BrowserActivity::class.java).putExtra(BrowserActivity.EXTRA_TV, false)
        if (url != null) i.data = Uri.parse(url)
        val a = Robolectric.buildActivity(BrowserActivity::class.java, i).setup().get()
        ShadowLooper.idleMainLooper()
        return a
    }

    @After
    fun tearDown() = BrowserHolder.discard()

    private fun pull(a: BrowserActivity, downY: Float, moveY: Float, atTop: Boolean) {
        a.pageAtTopOverrideForTest = atTop
        a.dispatchWebTouchForTest(MotionEvent.ACTION_DOWN, downY)
        a.dispatchWebTouchForTest(MotionEvent.ACTION_MOVE, moveY)
        a.dispatchWebTouchForTest(MotionEvent.ACTION_UP, moveY)
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun keyHelpDoesNotOpenOnPhoneEvenOnFirstLaunch() {
        val a = launch(showHelp = true)
        assertFalse(a.isKeyHelpVisible())
    }

    @Test
    fun startPageShowsBar() {
        val a = launch(url = null)
        assertTrue(a.isBarVisible())
        assertFalse(a.isKeyHelpVisible())
    }

    @Test
    fun contentPageHidesBar() {
        val a = launch()
        assertFalse(a.isBarVisible())
    }

    @Test
    fun pullAtTopShowsBarAndScrollDownHidesIt() {
        val a = launch()
        assertFalse(a.isBarVisible())
        val d = a.resources.displayMetrics.density
        val need = AddressBarPull.PULL_DP * d
        pull(a, downY = 200f, moveY = 200f + need, atTop = true)
        assertTrue(a.isBarVisible())
        a.onPageScrolledForTest(0, 20)
        ShadowLooper.idleMainLooper()
        assertFalse(a.isBarVisible())
    }

    @Test
    fun shortPullOrPullWhenNotAtTopDoesNotShowBar() {
        val a = launch()
        val d = a.resources.displayMetrics.density
        val need = AddressBarPull.PULL_DP * d
        pull(a, downY = 200f, moveY = 200f + need / 2f, atTop = true)
        assertFalse(a.isBarVisible())
        pull(a, downY = 200f, moveY = 200f + need + 20f, atTop = false)
        assertFalse(a.isBarVisible())
    }

    @Test
    fun pullFromTopEdgeShowsBarEvenIfPageNotAtTop() {
        val a = launch()
        val d = a.resources.displayMetrics.density
        val need = AddressBarPull.PULL_DP * d
        pull(a, downY = 8f, moveY = 8f + need, atTop = false)
        assertTrue(a.isBarVisible())
    }

    @Test
    fun swipeIntoPageHidesRevealedBar() {
        val a = launch()
        val d = a.resources.displayMetrics.density
        val need = AddressBarPull.PULL_DP * d
        pull(a, downY = 200f, moveY = 200f + need, atTop = true)
        assertTrue(a.isBarVisible())
        a.pageAtTopOverrideForTest = true
        a.dispatchWebTouchForTest(MotionEvent.ACTION_DOWN, 300f)
        a.dispatchWebTouchForTest(MotionEvent.ACTION_MOVE, 300f - need)
        a.dispatchWebTouchForTest(MotionEvent.ACTION_UP, 300f - need)
        ShadowLooper.idleMainLooper()
        assertFalse(a.isBarVisible())
    }

    @Test
    fun leavingPageKeepsStartBarAndHidesContentBar() {
        val a = launch()
        val d = a.resources.displayMetrics.density
        pull(a, downY = 200f, moveY = 200f + AddressBarPull.PULL_DP * d, atTop = true)
        assertTrue(a.isBarVisible())
        a.hideContentBarForTest()
        assertFalse(a.isBarVisible())
        a.showStartForTest()
        ShadowLooper.idleMainLooper()
        assertTrue(a.isBarVisible())
    }
}
