package id.yonbox.app.domain

import id.yonbox.app.shell.ActiveBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureAccessTest {

    @Test
    fun premiumIsLockedOnlyWhenNoBackendConnected() {
        assertFalse(FeatureAccess.isPremiumUnlocked(ActiveBackend.NONE))
        assertTrue(FeatureAccess.isPremiumUnlocked(ActiveBackend.WIRELESS_ADB))
        assertTrue(FeatureAccess.isPremiumUnlocked(ActiveBackend.SHIZUKU))
    }

    @Test
    fun allStandardAndPremiumFeaturesHaveNonBlankDescriptions() {
        assertTrue(FeatureAccess.standardFeatures.isNotEmpty())
        FeatureAccess.standardFeatures.forEach { feat ->
            assertTrue("Standard title blank", feat.title.isNotBlank())
            assertTrue("Standard summary blank", feat.summary.isNotBlank())
        }

        assertEquals(PremiumFeature.entries.size, FeatureAccess.premiumFeatures.size)
        FeatureAccess.premiumFeatures.forEach { feat ->
            assertTrue("Premium title blank for $feat", feat.title.isNotBlank())
            assertTrue("Premium shortSummary blank for $feat", feat.shortSummary.isNotBlank())
            assertTrue("Premium whyAdbNeeded blank for $feat", feat.whyAdbNeeded.isNotBlank())
            assertTrue("Premium category blank for $feat", feat.category.isNotBlank())
        }
    }

    @Test
    fun premiumFeatureTitlesAreUnique() {
        val titles = FeatureAccess.premiumFeatures.map { it.title }
        assertEquals(titles.size, titles.distinct().size)
    }
}
