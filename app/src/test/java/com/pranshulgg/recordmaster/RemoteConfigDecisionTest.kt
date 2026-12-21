package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.data.RemoteAnnouncement
import com.pranshulgg.recordmaster.core.data.RemoteConfigSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigDecisionTest {

    @Test
    fun announcementMatchesAnyVersionWhenTargetBlank() {
        val announcement = RemoteAnnouncement(
            id = "a1",
            title = "Title",
            message = "Message",
            targetAppVersions = null,
        )

        assertTrue(announcement.matchesAppVersion("2.0.3"))
        assertTrue(announcement.shouldShow("2.0.3", lastSeenId = ""))
    }

    @Test
    fun announcementMatchesSpecificOrWildcardVersions() {
        val specific = RemoteAnnouncement(
            id = "a2",
            title = "Title",
            message = "Message",
            targetAppVersions = "2.0.2,2.0.3",
        )
        val wildcard = RemoteAnnouncement(
            id = "a3",
            title = "Title",
            message = "Message",
            targetAppVersions = "*",
        )

        assertTrue(specific.matchesAppVersion("2.0.3"))
        assertFalse(specific.matchesAppVersion("2.0.4"))
        assertTrue(wildcard.matchesAppVersion("9.9.9"))
    }

    @Test
    fun showOnceAnnouncementIsHiddenAfterSeen() {
        val announcement = RemoteAnnouncement(
            id = "promo-1",
            title = "Title",
            message = "Message",
            showOnce = true,
            targetAppVersions = "2.0.3",
        )

        assertTrue(announcement.shouldShow("2.0.3", lastSeenId = ""))
        assertFalse(announcement.shouldShow("2.0.3", lastSeenId = "promo-1"))
        assertTrue(announcement.shouldShow("2.0.3", lastSeenId = "promo-0"))
    }

    @Test
    fun nonShowOnceAnnouncementCanRepeat() {
        val announcement = RemoteAnnouncement(
            id = "promo-2",
            title = "Title",
            message = "Message",
            showOnce = false,
        )

        assertTrue(announcement.shouldShow("2.0.3", lastSeenId = "promo-2"))
    }

    @Test
    fun disabledOrMismatchedAnnouncementNeverShows() {
        val disabled = RemoteAnnouncement(id = "", title = "Title", message = "Message")
        val mismatched = RemoteAnnouncement(
            id = "promo-3",
            title = "Title",
            message = "Message",
            targetAppVersions = "2.0.2",
        )

        assertFalse(disabled.shouldShow("2.0.3", lastSeenId = ""))
        assertFalse(mismatched.shouldShow("2.0.3", lastSeenId = ""))
    }

    @Test
    fun versionGateIsExactMatchNotAComparator() {
        // "2.0.3-beta" must not satisfy a config that asks for "2.0.3".
        val suffixed = RemoteAnnouncement(
            id = "gate-1",
            title = "Title",
            message = "Message",
            targetAppVersions = "2.0.3-beta",
        )
        assertFalse(suffixed.matchesAppVersion("2.0.3"))
        assertFalse(suffixed.shouldShow("2.0.3", lastSeenId = ""))

        // Any other version string is likewise an exact-token match.
        val exact = RemoteAnnouncement(
            id = "gate-2",
            title = "Title",
            message = "Message",
            targetAppVersions = "2.0.3",
        )
        assertTrue(exact.matchesAppVersion("2.0.3"))
        assertFalse(exact.matchesAppVersion("2.0.4"))
    }

    @Test
    fun showOnceSuppressesSameIdEvenWhenContentChanged() {
        val announcement = RemoteAnnouncement(
            id = "beta-popup-001",
            title = "Brand new title",
            message = "Brand new message",
            showOnce = true,
            targetAppVersions = "*",
        )

        // Already dismissed once under this id -> stays hidden, content or not.
        assertFalse(announcement.shouldShow("2.0.1", lastSeenId = "beta-popup-001"))

        // A different id (or showOnce off) reveals it again.
        assertTrue(announcement.shouldShow("2.0.1", lastSeenId = "beta-popup-002"))
        val repeatable = announcement.copy(id = "beta-popup-002", showOnce = false)
        assertTrue(repeatable.shouldShow("2.0.1", lastSeenId = "beta-popup-002"))
    }

    @Test
    fun wildcardTargetIsIgnoredForAnyVersion() {
        val wildcard = RemoteAnnouncement(
            id = "gate-3",
            title = "Title",
            message = "Message",
            targetAppVersions = "*",
        )
        assertTrue(wildcard.matchesAppVersion("9.9.9"))
        assertTrue(wildcard.shouldShow("9.9.9", lastSeenId = ""))
    }

    @Test
    fun startupRemoteFlowRunsOnlyWhenEnabledOnHome() {
        assertTrue(shouldRunRemoteStartup(remoteControlEnabled = true, startDestination = "Home"))
        assertFalse(shouldRunRemoteStartup(remoteControlEnabled = false, startDestination = "Home"))
        assertFalse(shouldRunRemoteStartup(remoteControlEnabled = true, startDestination = "Onboarding"))
        assertFalse(shouldRunRemoteStartup(remoteControlEnabled = true, startDestination = null))
    }

    @Test
    fun remoteConfigSourceDefaultsAndMapsIds() {
        assertEquals(RemoteConfigSource.MAIN, RemoteConfigSource.DEFAULT)
        assertEquals(RemoteConfigSource.MAIN, RemoteConfigSource.fromId(null))
        assertEquals(RemoteConfigSource.MAIN, RemoteConfigSource.fromId("unknown"))
        assertEquals(RemoteConfigSource.MAIN, RemoteConfigSource.fromId("main"))
        assertEquals(RemoteConfigSource.TWO_DOT_ZERO, RemoteConfigSource.fromId("2.0"))
        assertEquals(RemoteConfigSource.BUNDLED, RemoteConfigSource.fromId("bundled"))
        assertTrue(RemoteConfigSource.MAIN.url.contains("/main/"))
        assertTrue(RemoteConfigSource.TWO_DOT_ZERO.url.contains("/2.0/"))
        assertTrue(RemoteConfigSource.BUNDLED.url.contains("remote_config.json"))
    }

    @Test
    fun configSourceToggleCyclesThroughAllThreeSources() {
        assertEquals(RemoteConfigSource.TWO_DOT_ZERO, RemoteConfigSource.MAIN.next())
        assertEquals(RemoteConfigSource.BUNDLED, RemoteConfigSource.TWO_DOT_ZERO.next())
        assertEquals(RemoteConfigSource.MAIN, RemoteConfigSource.BUNDLED.next())
    }
}
