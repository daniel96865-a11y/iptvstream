package de.dgstudios.iptvstream.core.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressBarPullTest {
    private val pull = 96f
    private val edge = 80f

    @Test
    fun pullAtTopShowsBar() {
        assertTrue(AddressBarPull.shouldShow(true, 200f, pull, pull, edge, false, false))
    }

    @Test
    fun shortPullAtTopDoesNotShow() {
        assertFalse(AddressBarPull.shouldShow(true, 200f, pull - 1f, pull, edge, false, false))
    }

    @Test
    fun pullWhenNotAtTopDoesNotShow() {
        assertFalse(AddressBarPull.shouldShow(false, 200f, 200f, pull, edge, false, false))
    }

    @Test
    fun pullFromTopEdgeShowsEvenIfNotAtTop() {
        assertTrue(AddressBarPull.shouldShow(false, 10f, pull, pull, edge, false, false))
        assertFalse(AddressBarPull.shouldShow(false, edge + 1f, pull, pull, edge, false, false))
    }

    @Test
    fun startPageAndFullscreenNeverShow() {
        assertFalse(AddressBarPull.shouldShow(true, 0f, 200f, pull, edge, true, false))
        assertFalse(AddressBarPull.shouldShow(true, 0f, 200f, pull, edge, false, true))
    }

    @Test
    fun scrollDownHidesBar() {
        assertTrue(AddressBarPull.shouldHideOnScroll(10, false, false, false))
        assertFalse(AddressBarPull.shouldHideOnScroll(2, false, false, false))
        assertFalse(AddressBarPull.shouldHideOnScroll(-10, false, false, false))
        assertFalse(AddressBarPull.shouldHideOnScroll(20, true, false, false))
        assertFalse(AddressBarPull.shouldHideOnScroll(20, false, true, false))
        assertFalse(AddressBarPull.shouldHideOnScroll(20, false, false, true))
    }

    @Test
    fun swipeIntoPageHidesBar() {
        assertTrue(AddressBarPull.shouldHideOnSwipeIntoPage(false, false, false, pull, pull))
        assertFalse(AddressBarPull.shouldHideOnSwipeIntoPage(false, false, false, pull - 1f, pull))
        assertFalse(AddressBarPull.shouldHideOnSwipeIntoPage(true, false, false, 200f, pull))
        assertFalse(AddressBarPull.shouldHideOnSwipeIntoPage(false, true, false, 200f, pull))
    }
}
