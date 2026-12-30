package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.domain.usecase.BatteryHealthEvaluator
import com.omgore.nirvanaspace.domain.usecase.BatteryHealthTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryHealthEvaluatorTest {

    @Test
    fun sanitizePercent_rejectsOutOfRangeValues() {
        assertNull(BatteryHealthEvaluator.sanitizePercent(null))
        assertNull(BatteryHealthEvaluator.sanitizePercent(-1))
        assertNull(BatteryHealthEvaluator.sanitizePercent(101))
        assertEquals(0, BatteryHealthEvaluator.sanitizePercent(0))
        assertEquals(84, BatteryHealthEvaluator.sanitizePercent(84))
        assertEquals(100, BatteryHealthEvaluator.sanitizePercent(100))
    }

    @Test
    fun evaluate_mapsPercentToCorrectTiers() {
        assertEquals(BatteryHealthTier.UNKNOWN, BatteryHealthEvaluator.evaluate(null))
        assertEquals(BatteryHealthTier.UNKNOWN, BatteryHealthEvaluator.evaluate(-10))
        assertEquals(BatteryHealthTier.CRITICAL, BatteryHealthEvaluator.evaluate(10))
        assertEquals(BatteryHealthTier.LOW, BatteryHealthEvaluator.evaluate(25))
        assertEquals(BatteryHealthTier.MODERATE, BatteryHealthEvaluator.evaluate(55))
        assertEquals(BatteryHealthTier.GOOD, BatteryHealthEvaluator.evaluate(92))
    }

    @Test
    fun formatLabel_neverFabricatesMissingValues() {
        assertEquals("Unavailable", BatteryHealthEvaluator.formatLabel(null))
        assertEquals("N/A", BatteryHealthEvaluator.formatLabel(-1, "N/A"))
        assertEquals("75%", BatteryHealthEvaluator.formatLabel(75))
    }
}
