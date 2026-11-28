package de.dgstudios.iptvstream.core.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageNavTest {
    @Test
    fun dpadMetaOnlyWhenKeywordPresent() {
        assertTrue(PageNav.isDpadMeta("app dpad"))
        assertTrue(PageNav.isDpadMeta("DPAD"))
        assertFalse(PageNav.isDpadMeta("app"))
        assertFalse(PageNav.isDpadMeta(""))
        assertFalse(PageNav.isDpadMeta(null))
        assertTrue(PageNav.looksLikeTvWebApp("mhub", "app dpad"))
        assertFalse(PageNav.looksLikeTvWebApp("mhub", "app"))
        assertTrue(PageNav.looksLikeTvWebApp("tv-web-app", "true"))
        assertTrue(PageNav.looksLikeTvWebApp("d-pad", "1"))
        assertFalse(PageNav.looksLikeTvWebApp("description", "dpad"))
    }

    @Test
    fun jumpToAddressBarNeeds120msAndNoChange() {
        val p = PageNav.Probe(10, "BODY", false)
        assertFalse(PageNav.shouldJumpToAddressBar(50, p, p, isRepeat = false, dpadPage = false))
        assertTrue(PageNav.shouldJumpToAddressBar(120, p, p, isRepeat = false, dpadPage = false))
        assertTrue(PageNav.shouldJumpToAddressBar(200, p, p, isRepeat = false, dpadPage = false))
        assertFalse(PageNav.shouldJumpToAddressBar(200, p, p, isRepeat = true, dpadPage = false))
        assertFalse(PageNav.shouldJumpToAddressBar(200, p, p, isRepeat = false, dpadPage = true))
        assertFalse(PageNav.shouldJumpToAddressBar(200, p, p.copy(inInput = true), isRepeat = false, dpadPage = false))
        assertFalse(PageNav.shouldJumpToAddressBar(200, p, p.copy(scroll = 11), isRepeat = false, dpadPage = false))
        assertFalse(PageNav.shouldJumpToAddressBar(200, p, p.copy(focus = "A"), isRepeat = false, dpadPage = false))
    }

    @Test
    fun parseProbeAndHitFromJs() {
        assertEquals(PageNav.Probe(42, "BODY", false), PageNav.parseProbe("42|BODY|0"))
        assertEquals(PageNav.Probe(42, "q", true), PageNav.parseProbe("\"42|q|1\""))
        val hit = PageNav.parseHit("\"https://ex.test/a\\thttps://ex.test/i.png\\tBild\"")
        assertNotNull(hit)
        assertEquals("https://ex.test/a", hit!!.href)
        assertEquals("https://ex.test/i.png", hit.src)
        assertEquals("Bild", hit.text)
        assertTrue(hit.hasLink)
        assertEquals("https://ex.test/a", hit.link)
        assertNull(PageNav.parseHit("none"))
        assertNull(PageNav.parseHit("\"none\""))
    }

    @Test
    fun themeAndToolbarColors() {
        assertEquals(0xFF112233.toInt(), PageNav.parseColor("#123"))
        assertEquals(0xFF336699.toInt(), PageNav.parseColor("#336699"))
        assertEquals(0xFF0A0B0C.toInt(), PageNav.parseColor("rgb(10, 11, 12)"))
        assertEquals(0xFF010203.toInt(), PageNav.parseColor("rgba(1,2,3,0.5)"))
        assertNull(PageNav.parseColor("transparent"))
        val dark = PageNav.toolbarColor(0xFF112233.toInt(), 0xFF111827.toInt())
        assertEquals(0xFF112233.toInt(), dark)
        val light = PageNav.toolbarColor(0xFFFFFFFF.toInt(), 0xFF111827.toInt())
        assertTrue((light and 0x00FFFFFF) < 0x808080)
    }

    @Test
    fun downloadNameFromDispositionOrUrl() {
        assertEquals("film.mp4", PageNav.downloadName("attachment; filename=\"film.mp4\"", "https://x/a.bin", "video/mp4"))
        assertEquals("a.bin", PageNav.downloadName(null, "https://x/path/a.bin?x=1", null))
        assertEquals("bild", PageNav.downloadName(null, null, "image/jpeg"))
    }

    @Test
    fun tabsAndScrollMemory() {
        val tabs = PageNav.Tabs()
        tabs.remember("https://a.test", "A", 10)
        tabs.open("https://b.test", "B")
        assertEquals(2, tabs.size)
        assertEquals("https://b.test", tabs.current?.url)
        tabs.remember("https://b.test", "B", 80)
        val prev = tabs.closeCurrent()
        assertEquals("https://a.test", prev?.url)
        assertEquals(10, prev?.scrollY)
        val mem = PageNav.ScrollMemory()
        mem.save("https://a.test#x", 44)
        assertEquals(44, mem.get("https://a.test"))
        assertNull(mem.get("about:blank"))
    }

    @Test
    fun jsStringUnescapesJson() {
        assertEquals("go", PageNav.jsString("\"go\""))
        assertEquals("a\tb", PageNav.jsString("\"a\\tb\""))
        assertNull(PageNav.jsString("null"))
        assertEquals("plain", PageNav.jsString("plain"))
    }
}
