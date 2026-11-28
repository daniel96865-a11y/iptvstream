package de.dgstudios.iptvstream.core.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserKeyHelpTest {
    @Test
    fun tvLinesCoverTheNewShortcuts() {
        val text = BrowserKeyHelp.lines(tv = true).joinToString(" | ") { it.key + ": " + it.meaning }
        assertTrue(text.contains("Pfeil hoch halten"))
        assertTrue(text.contains("800"))
        assertTrue(text.contains("kurz drücken"))
        assertTrue(text.contains("jedem Modus"))
        assertTrue(text.contains("Menü-Taste"))
        assertTrue(text.contains("Zurück"))
        assertTrue(text.contains("die Leiste verschwindet"))
        assertTrue(text.contains("OK halten"))
        assertFalse(text.contains("Antippen markiert"))
        assertEquals("OK schließt diese Übersicht", BrowserKeyHelp.footer(true))
        assertEquals("Tasten-Hilfe", BrowserKeyHelp.TITLE)
    }

    @Test
    fun phoneLinesAreDifferent() {
        val text = BrowserKeyHelp.lines(tv = false).joinToString(" | ") { it.key + ": " + it.meaning }
        assertTrue(text.contains("Adressleiste"))
        assertTrue(text.contains("⋮ Menü"))
        assertTrue(text.contains("Zurück halten"))
        assertFalse(text.contains("Pfeil hoch halten"))
        assertTrue(BrowserKeyHelp.footer(false).contains("OK"))
    }
}
