package id.yonbox.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun officialReleaseIsNewerThanBeta() {
        assertTrue(VersionComparator.isNewer("v0.1.0", "0.1.0-beta.1"))
        assertTrue(VersionComparator.isNewer("0.1.0", "0.1.0-beta.9"))
        assertTrue(VersionComparator.isNewer("v0.1.0", "0.1.0-rc.1"))
    }

    @Test
    fun betaOrderingWorksAccurately() {
        assertTrue(VersionComparator.isNewer("v0.1.0-beta.2", "0.1.0-beta.1"))
        assertTrue(VersionComparator.isNewer("v0.1.0-beta.10", "0.1.0-beta.2"))
        assertTrue(VersionComparator.isNewer("v0.1.0-rc.1", "0.1.0-beta.5"))
        assertFalse(VersionComparator.isNewer("v0.1.0-beta.1", "0.1.0-beta.1"))
        assertFalse(VersionComparator.isNewer("v0.1.0-beta.1", "0.1.0"))
    }

    @Test
    fun majorMinorPatchComparison() {
        assertTrue(VersionComparator.isNewer("v0.1.1", "0.1.0"))
        assertTrue(VersionComparator.isNewer("v0.2.0", "0.1.9"))
        assertTrue(VersionComparator.isNewer("v1.0.0", "0.9.9"))
        assertFalse(VersionComparator.isNewer("v0.1.0", "0.1.0"))
        assertFalse(VersionComparator.isNewer("invalid-tag", "0.1.0-beta.1"))
    }
}
