package ch.compteurauto.app.domain

import kotlin.math.pow

/**
 * Calcule l'altitude en mètres en utilisant prioritairement le baromètre matériel s'il existe
 * (recalé lentement par l'altitude GPS fiable pour compenser les variations météo),
 * ou l'altitude GPS lissée en repli.
 */
class AltitudeFusionFilter(
    private val hasBarometer: Boolean
) {
    private var latestRawBaroAltitudeM: Double? = null
    private var baroToGpsOffsetM: Double? = null
    private var smoothedGpsAltitudeM: Double? = null

    val currentOffsetMeters: Double?
        get() = baroToGpsOffsetM

    fun restoreState(lastAltitudeM: Double?, savedOffsetM: Double?) {
        smoothedGpsAltitudeM = lastAltitudeM
        baroToGpsOffsetM = savedOffsetM
    }

    fun reset() {
        latestRawBaroAltitudeM = null
        baroToGpsOffsetM = null
        smoothedGpsAltitudeM = null
    }

    /**
     * Conversion pression atmosphérique (hPa) -> altitude barométrique standard (m).
     */
    fun pressureHpaToAltitudeMeters(pressureHpa: Float): Double {
        val ratio = (pressureHpa.toDouble() / STANDARD_SEA_LEVEL_HPA).coerceIn(0.1, 1.5)
        return 44_330.0 * (1.0 - ratio.pow(0.190294957))
    }

    /**
     * Reçoit une nouvelle mesure barométrique (en hPa).
     * Retourne l'altitude recalée si disponible, sinon null tant qu'aucun recalage GPS n'a eu lieu.
     */
    fun onPressureSample(pressureHpa: Float): Pair<Double, AltitudeSource>? {
        if (!hasBarometer || pressureHpa !in 300f..1100f) return null
        val rawBaroM = pressureHpaToAltitudeMeters(pressureHpa)
        latestRawBaroAltitudeM = rawBaroM

        val offset = baroToGpsOffsetM
        return if (offset != null) {
            (rawBaroM + offset) to AltitudeSource.BAROMETER
        } else {
            // Avant le premier recalage GPS, on utilise l'altitude barométrique standard
            rawBaroM to AltitudeSource.BAROMETER
        }
    }

    /**
     * Reçoit une altitude GPS (en mètres) et sa précision horizontale/verticale.
     * En présence d'un baromètre, recale progressivement la dérive atmosphérique.
     * Sans baromètre, applique un lissage exponentiel pour éliminer le bruit vertical.
     */
    fun onGpsAltitude(
        gpsAltitudeM: Double,
        horizontalAccuracyM: Float,
        verticalAccuracyM: Float? = null
    ): Pair<Double, AltitudeSource> {
        val gpsReliable = horizontalAccuracyM <= 25f &&
            (verticalAccuracyM == null || verticalAccuracyM <= 30f)

        val prevGps = smoothedGpsAltitudeM
        val filteredGps = if (prevGps == null) {
            gpsAltitudeM
        } else if (gpsReliable) {
            prevGps + GPS_SMOOTHING_ALPHA * (gpsAltitudeM - prevGps)
        } else {
            prevGps
        }
        smoothedGpsAltitudeM = filteredGps

        val rawBaro = latestRawBaroAltitudeM
        if (hasBarometer && rawBaro != null) {
            if (gpsReliable) {
                val targetOffset = filteredGps - rawBaro
                val prevOffset = baroToGpsOffsetM
                baroToGpsOffsetM = if (prevOffset == null) {
                    targetOffset
                } else {
                    prevOffset + BARO_RECALIBRATION_ALPHA * (targetOffset - prevOffset)
                }
            }
            val effectiveOffset = baroToGpsOffsetM ?: 0.0
            return (rawBaro + effectiveOffset) to AltitudeSource.BAROMETER
        }

        return filteredGps to AltitudeSource.GPS
    }

    companion object {
        private const val STANDARD_SEA_LEVEL_HPA = 1013.25
        private const val GPS_SMOOTHING_ALPHA = 0.25
        private const val BARO_RECALIBRATION_ALPHA = 0.08
    }
}
