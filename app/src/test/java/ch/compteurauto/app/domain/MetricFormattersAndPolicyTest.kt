package ch.compteurauto.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetricFormattersAndPolicyTest {

    @Test
    fun `formate la distance au pas exact de 10 metres`() {
        assertEquals("0,00 km", MetricFormatters.formatDistanceKmWithUnit(0.0))
        assertEquals("0,01 km", MetricFormatters.formatDistanceKmWithUnit(10.0))
        assertEquals("0,02 km", MetricFormatters.formatDistanceKmWithUnit(16.0))
        assertEquals("12,35 km", MetricFormatters.formatDistanceKmWithUnit(12_346.0))
        assertEquals("85", MetricFormatters.formatSpeedDigits(84.6))
        assertEquals("542 m", MetricFormatters.formatAltitudeMeters(542.4))
    }

    @Test
    fun `bascule en mode economie batterie apres 30 secondes d arret puis revient actif`() {
        val policy = AdaptiveGpsPolicy()
        assertFalse(policy.evaluate(speedKmh = 50.0, nowMs = 1_000L))
        assertFalse(policy.isPowerSaveMode)

        // Arrêt au feu rouge
        assertFalse(policy.evaluate(speedKmh = 0.0, nowMs = 10_000L))
        assertFalse(policy.evaluate(speedKmh = 0.5, nowMs = 35_000L))
        // Au bout de 30 s d'arrêt -> passe en mode éco
        assertTrue(policy.evaluate(speedKmh = 0.0, nowMs = 40_000L))
        assertTrue(policy.isPowerSaveMode)

        // Reprise du mouvement -> retour immédiat mode actif
        assertTrue(policy.evaluate(speedKmh = 12.0, nowMs = 46_000L))
        assertFalse(policy.isPowerSaveMode)
    }
}
