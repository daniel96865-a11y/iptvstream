package de.dgstudios.iptvstream.core.browser

import de.dgstudios.iptvstream.core.browser.AddressBarHold.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressBarHoldTest {
    @Test
    fun shortPressDoesNotOpen() {
        assertEquals(Action.PROGRESS, AddressBarHold.decide(down = true, heldMs = 0, alreadyOpened = false))
        assertEquals(Action.PROGRESS, AddressBarHold.decide(down = true, heldMs = 400, alreadyOpened = false))
        assertEquals(Action.PROGRESS, AddressBarHold.decide(down = true, heldMs = 799, alreadyOpened = false))
        assertEquals(Action.CANCEL, AddressBarHold.decide(down = false, heldMs = 200, alreadyOpened = false))
    }

    @Test
    fun longPressFromAnywhereOpens() {
        assertEquals(Action.OPEN, AddressBarHold.decide(down = true, heldMs = AddressBarHold.LONG_MS, alreadyOpened = false))
        assertEquals(Action.OPEN, AddressBarHold.decide(down = true, heldMs = 1200, alreadyOpened = false))
        assertEquals(Action.NONE, AddressBarHold.decide(down = true, heldMs = 1200, alreadyOpened = true))
    }

    @Test
    fun progressFillsOver800ms() {
        assertEquals(0f, AddressBarHold.progress(0), 0.001f)
        assertEquals(0.5f, AddressBarHold.progress(400), 0.001f)
        assertEquals(1f, AddressBarHold.progress(800), 0.001f)
        assertTrue(AddressBarHold.progress(1600) == 1f)
        assertEquals(800L, AddressBarHold.LONG_MS)
    }
}
