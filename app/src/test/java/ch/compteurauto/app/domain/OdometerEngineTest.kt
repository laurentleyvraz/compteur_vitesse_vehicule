package ch.compteurauto.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OdometerEngineTest {

    @Test
    fun `cumule exactement la distance en mouvement a 10 metres pres`() {
        val engine = OdometerEngine()
        // Déplacement vers le nord : 1 degré de latitude ≈ 111 195 m
        // 0.00018 degré ≈ 20 m par seconde (~72 km/h)
        val baseLat = 46.5197
        val baseLon = 6.6323
        var time = 1_000_000L

        for (i in 0..50) {
            val res = engine.onGpsSample(
                GpsSample(
                    latitude = baseLat + i * 0.00018,
                    longitude = baseLon,
                    timestampMs = time,
                    accuracyMeters = 5f,
                    speedMps = 20f, // 72 km/h
                    altitudeMeters = 495.0
                )
            )
            assertTrue(res.accepted)
            time += 1_000L
        }

        // 50 pas d'environ 20,015 m = ~1000,7 m = 1,00 km
        assertEquals(1000.7, engine.totalDistanceMeters, 10.0)
        assertEquals("1,00 km", MetricFormatters.formatDistanceKmWithUnit(engine.totalDistanceMeters))
        assertEquals(72.0, engine.currentSpeedKmh, 1.0)
    }

    @Test
    fun `ignore la derive GPS a l arret`() {
        val engine = OdometerEngine()
        val baseLat = 46.2044
        val baseLon = 6.1432
        var time = 10_000L

        // Point initial
        engine.onGpsSample(GpsSample(baseLat, baseLon, time, 6f, 0f, 380.0))

        // 20 secondes au feu rouge avec légère dérive de ~2 m autour du point
        for (i in 1..20) {
            time += 1_000L
            val jitter = if (i % 2 == 0) 0.000015 else -0.000015
            engine.onGpsSample(
                GpsSample(
                    latitude = baseLat + jitter,
                    longitude = baseLon + jitter,
                    timestampMs = time,
                    accuracyMeters = 6f,
                    speedMps = 0.2f, // 0,72 km/h < 2 km/h
                    altitudeMeters = 380.0
                )
            )
        }

        assertEquals(0.0, engine.totalDistanceMeters, 0.01)
        assertEquals(0.0, engine.currentSpeedKmh, 0.01)
    }

    @Test
    fun `rejette les points imprecis et les teleportations aberrantes`() {
        val engine = OdometerEngine()
        engine.onGpsSample(GpsSample(46.5000, 6.6000, 1_000L, 5f, 15f, 500.0))

        // Point imprécis (> 20 m)
        val imprecise = engine.onGpsSample(GpsSample(46.5010, 6.6000, 2_000L, 45f, 15f, 500.0))
        assertFalse(imprecise.accepted)
        assertEquals(0.0, engine.totalDistanceMeters, 0.01)

        // Téléportation de 50 km en 1 seconde
        val teleport = engine.onGpsSample(GpsSample(47.0000, 6.6000, 2_000L, 5f, 15f, 500.0))
        assertFalse(teleport.accepted)
        assertEquals(0.0, engine.totalDistanceMeters, 0.01)
    }

    @Test
    fun `restaure sans perte apres arret de l app`() {
        val engine = OdometerEngine()
        engine.restore(
            distanceMeters = 14_560.0,
            lastLat = 46.5197,
            lastLon = 6.6323,
            lastTimeMs = 50_000L
        )
        assertEquals("14,56 km", MetricFormatters.formatDistanceKmWithUnit(engine.totalDistanceMeters))

        engine.reset()
        assertEquals(0.0, engine.totalDistanceMeters, 0.001)
        assertEquals("0,00 km", MetricFormatters.formatDistanceKmWithUnit(engine.totalDistanceMeters))
    }
}
