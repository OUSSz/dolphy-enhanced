package com.droid.dolphy

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests for [RootDetector], [RootUtils], [RootStatus] and [RootFlavor].
 *
 * The flavour names, the status labels and the data-class behaviour are pure
 * Kotlin and fully covered. The live probe ([RootDetector.status]) shells out
 * to `su`, so its assertions describe a non-rooted machine: the CI runner
 * (ubuntu-latest, unprivileged user, no `su` binary in the checked paths)
 * must report not-rooted, and repeated calls must agree with each other
 * through the one-minute cache. On a rooted machine these probe assertions
 * would not hold — that is the detector doing its job, not a broken test.
 */
class RootDetectorTest {

    @After
    fun clearCache() {
        RootDetector.invalidate()
    }

    // ------------------------------------------------------------------
    // RootFlavor display names
    // ------------------------------------------------------------------

    @Test
    fun `every root flavour has a display name`() {
        assertEquals("—", RootFlavor.NONE.displayName)
        assertEquals("Magisk", RootFlavor.MAGISK.displayName)
        assertEquals("KernelSU", RootFlavor.KERNEL_SU.displayName)
        assertEquals("APatch", RootFlavor.APATCH.displayName)
        assertEquals("SuperSU", RootFlavor.SUPERSU.displayName)
        assertEquals("su", RootFlavor.UNKNOWN.displayName)
    }

    // ------------------------------------------------------------------
    // RootStatus labels and defaults
    // ------------------------------------------------------------------

    @Test
    fun `a fresh status is not rooted and has no details`() {
        val status = RootStatus()
        assertFalse(status.rooted)
        assertEquals(RootFlavor.NONE, status.flavor)
        assertNull(status.suPath)
        assertNull(status.version)
        assertFalse(status.timedOut)
        assertEquals("—", status.label)
    }

    @Test
    fun `the label shows the flavour name when rooted`() {
        assertEquals("Magisk", RootStatus(rooted = true, flavor = RootFlavor.MAGISK).label)
        assertEquals("KernelSU", RootStatus(rooted = true, flavor = RootFlavor.KERNEL_SU).label)
        assertEquals("APatch", RootStatus(rooted = true, flavor = RootFlavor.APATCH).label)
        assertEquals("SuperSU", RootStatus(rooted = true, flavor = RootFlavor.SUPERSU).label)
    }

    @Test
    fun `the label falls back to su for an unknown root flavour`() {
        assertEquals("su", RootStatus(rooted = true, flavor = RootFlavor.UNKNOWN).label)
    }

    @Test
    fun `the label is a dash when not rooted whatever the flavour says`() {
        assertEquals("—", RootStatus(rooted = false, flavor = RootFlavor.MAGISK).label)
        assertEquals("—", RootStatus(rooted = true, flavor = RootFlavor.NONE).label)
    }

    @Test
    fun `statuses compare by value and copy cleanly`() {
        val first = RootStatus(rooted = true, flavor = RootFlavor.MAGISK, suPath = "/sbin/su", version = "26.1")
        assertEquals(first, first.copy())
        assertEquals("27.0", first.copy(version = "27.0").version)
        assertEquals(first.suPath, first.copy(version = "27.0").suPath)
    }

    // ------------------------------------------------------------------
    // Live probe on a non-rooted machine (CI)
    // ------------------------------------------------------------------

    @Test
    fun `the probe reports not rooted on this machine`() {
        val status = RootDetector.status(force = true)
        assertFalse(status.rooted)
        assertEquals(RootFlavor.NONE, status.flavor)
        assertNull(status.suPath)
        assertNull(status.version)
        assertFalse(status.timedOut)
        assertEquals("—", status.label)
    }

    @Test
    fun `the probe result is cached for a minute`() {
        val first = RootDetector.status(force = true)
        val second = RootDetector.status()
        assertEquals(first, second)
    }

    @Test
    fun `invalidate drops the cache and the next probe agrees`() {
        val before = RootDetector.status(force = true)
        RootDetector.invalidate()
        val after = RootDetector.status()
        assertEquals(before, after)
    }

    @Test
    fun `RootUtils reports the same status as the detector`() {
        assertFalse(RootUtils.isRooted())
        assertEquals(RootDetector.status(), RootUtils.status())
    }
}
