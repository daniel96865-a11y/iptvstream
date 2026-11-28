package de.dgstudios.iptvstream.core.browser

import de.dgstudios.iptvstream.core.browser.AddressBarHold.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressBarHoldTest {
    @Test
    fun shortPressAtEdgeDoesNotOpen() {
        assertEquals(Action.PROGRESS, AddressBarHold.decide(down = true, heldMs = 0, atEdge = true, alreadyOpened = false))
        assertEquals(Action.PROGRESS, AddressBarHold.decide(down = true, heldMs = 400, atEdge = true, alreadyOpened = false))
        assertEquals(Action.CANCEL, AddressBarHold.decide(down = false, heldMs = 200, atEdge = true, alreadyOpened = false))
    }

    @Test
    fun longPressAtEdgeOpens() {
        assertEquals(Action.OPEN, AddressBarHold.decide(down = true, heldMs = AddressBarHold.LONG_MS, atEdge = true, alreadyOpened = false))
        assertEquals(Action.OPEN, AddressBarHold.decide(down = true, heldMs = 900, atEdge = true, alreadyOpened = false))
        assertEquals(Action.NONE, AddressBarHold.decide(down = true, heldMs = 900, atEdge = true, alreadyOpened = true))
    }

    @Test
    fun holdAwayFromEdgeNeverOpens() {
        assertEquals(Action.NONE, AddressBarHold.decide(down = true, heldMs = 900, atEdge = false, alreadyOpened = false))
        assertEquals(Action.CANCEL, AddressBarHold.decide(down = false, heldMs = 900, atEdge = false, alreadyOpened = false))
    }

    @Test
    fun progressFillsOver600ms() {
        assertEquals(0f, AddressBarHold.progress(0), 0.001f)
        assertEquals(0.5f, AddressBarHold.progress(300), 0.001f)
        assertEquals(1f, AddressBarHold.progress(600), 0.001f)
        assertTrue(AddressBarHold.progress(1200) == 1f)
    }
}
