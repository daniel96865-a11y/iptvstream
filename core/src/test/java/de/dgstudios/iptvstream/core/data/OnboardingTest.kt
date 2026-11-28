package de.dgstudios.iptvstream.core.data

import de.dgstudios.iptvstream.core.data.db.ProfileEntity
import de.dgstudios.iptvstream.core.data.db.ProfileType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test
    fun firstLaunchShowsOnboardingUntilDone() {
        assertFalse(Onboarding.shouldShow(loaded = false, done = false))
        assertTrue(Onboarding.shouldShow(loaded = true, done = false))
        assertFalse(Onboarding.shouldShow(loaded = true, done = true))
    }

    @Test
    fun existingInstallWithProfilesIsNotForcedBackToLogin() {
        assertTrue(Onboarding.markDoneForExistingInstall(hadProfiles = true))
        assertFalse(Onboarding.markDoneForExistingInstall(hadProfiles = false))
    }

    @Test
    fun onlyNonFreeProfilesCountAsProviderAccess() {
        val free = ProfileEntity(id = 1, name = "Freie Sender", type = ProfileType.FREE, url = "de")
        val xtream = ProfileEntity(id = 2, name = "Anbieter", type = ProfileType.XTREAM, url = "http://x")
        val m3u = ProfileEntity(id = 3, name = "Liste", type = ProfileType.M3U, url = "http://list.m3u")
        assertFalse(Onboarding.isProvider(null))
        assertFalse(Onboarding.isProvider(free))
        assertTrue(Onboarding.isProvider(xtream))
        assertTrue(Onboarding.isProvider(m3u))
        assertFalse(Onboarding.hasProvider(emptyList()))
        assertFalse(Onboarding.hasProvider(listOf(free)))
        assertTrue(Onboarding.hasProvider(listOf(free, xtream)))
    }
}
