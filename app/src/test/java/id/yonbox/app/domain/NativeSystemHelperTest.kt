package id.yonbox.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeSystemHelperTest {

    @Test
    fun brightnessConversionStaysWithinSafeBounds() {
        assertEquals(12, NativeSystemHelper.brightnessPercentToSystemValue(1))
        assertEquals(64, NativeSystemHelper.brightnessPercentToSystemValue(25))
        assertEquals(128, NativeSystemHelper.brightnessPercentToSystemValue(50))
        assertEquals(255, NativeSystemHelper.brightnessPercentToSystemValue(100))

        assertEquals(50, NativeSystemHelper.systemValueToBrightnessPercent(128))
        assertEquals(100, NativeSystemHelper.systemValueToBrightnessPercent(255))
    }

    @Test
    fun batteryCurrentNormalizerHandlesMicroAmpsAndMilliAmps() {
        // Qualcomm/Xiaomi microamps (negative when discharging, positive when charging)
        assertEquals(1250, NativeSystemHelper.normalizeCurrentMa(-1_250_000))
        assertEquals(3400, NativeSystemHelper.normalizeCurrentMa(3_400_000))
        // Legacy milliamps OEMs
        assertEquals(850, NativeSystemHelper.normalizeCurrentMa(-850))
        assertEquals(0, NativeSystemHelper.normalizeCurrentMa(0))
        assertEquals(0, NativeSystemHelper.normalizeCurrentMa(Int.MIN_VALUE))
    }

    @Test
    fun computePowerWattsCalculatesAccurately() {
        val watts = NativeSystemHelper.computePowerWatts(currentMa = 2000, voltageMv = 4000)
        assertTrue(kotlin.math.abs(watts - 8.0f) < 0.01f)
        assertEquals(0f, NativeSystemHelper.computePowerWatts(0, 4000), 0.001f)
    }
}
