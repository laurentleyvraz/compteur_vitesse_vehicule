package ch.compteurauto.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AltitudeFusionFilterTest {

    @Test
    fun `utilise le barometre recale par GPS quand le capteur est present`() {
        val filter = AltitudeFusionFilter(hasBarometer = true)
        val initial = filter.onPressureSample(955.0f)
        assertNotNull(initial)
        assertEquals(AltitudeSource.BAROMETER, initial!!.second)

        // Recalage par altitude GPS précise à 520 m
        val (altAfterGps, source) = filter.onGpsAltitude(520.0, horizontalAccuracyM = 6f)
        assertEquals(AltitudeSource.BAROMETER, source)
        assertEquals(520.0, altAfterGps, 1.0)
    }

    @Test
    fun `se replie sur l altitude GPS lissee sans barometre`() {
        val filter = AltitudeFusionFilter(hasBarometer = false)
        val (alt1, src1) = filter.onGpsAltitude(500.0, horizontalAccuracyM = 8f)
        assertEquals(AltitudeSource.GPS, src1)
        assertEquals(500.0, alt1, 0.1)

        // Pic de bruit GPS isolé : lissé
        val (alt2, src2) = filter.onGpsAltitude(520.0, horizontalAccuracyM = 8f)
        assertEquals(AltitudeSource.GPS, src2)
        assertEquals(505.0, alt2, 0.5)
    }
}
