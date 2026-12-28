package ch.compteurauto.app.domain

/**
 * Moteur pur Kotlin de calcul de vitesse numérique et d'odomètre (précision à 10 m près).
 * Filtre les points GPS imprécis, la dérive à l'arrêt et les sauts aberrants.
 */
class OdometerEngine(
    private val maxAcceptedAccuracyMeters: Float = 20f,
    private val stationarySpeedThresholdKmh: Double = 2.0,
    private val maxPlausibleSpeedKmh: Double = 320.0
) {
    var totalDistanceMeters: Double = 0.0
        private set

    var currentSpeedKmh: Double = 0.0
        private set

    var lastAcceptedLat: Double? = null
        private set

    var lastAcceptedLon: Double? = null
        private set

    var lastAcceptedTimeMs: Long? = null
        private set

    private var smoothedSpeedKmh: Double = 0.0

    fun restore(
        distanceMeters: Double,
        lastLat: Double?,
        lastLon: Double?,
        lastTimeMs: Long?
    ) {
        totalDistanceMeters = distanceMeters.coerceAtLeast(0.0)
        lastAcceptedLat = lastLat
        lastAcceptedLon = lastLon
        lastAcceptedTimeMs = lastTimeMs
        currentSpeedKmh = 0.0
        smoothedSpeedKmh = 0.0
    }

    fun reset() {
        totalDistanceMeters = 0.0
        currentSpeedKmh = 0.0
        smoothedSpeedKmh = 0.0
        lastAcceptedLat = null
        lastAcceptedLon = null
        lastAcceptedTimeMs = null
    }

    /**
     * À appeler lors d'une pause ou d'une reprise pour éviter de compter une ligne droite
     * parcourue pendant que le compteur était en pause.
     */
    fun breakContinuity() {
        lastAcceptedLat = null
        lastAcceptedLon = null
        lastAcceptedTimeMs = null
        currentSpeedKmh = 0.0
        smoothedSpeedKmh = 0.0
    }

    data class UpdateResult(
        val accepted: Boolean,
        val speedKmh: Double,
        val totalDistanceMeters: Double,
        val addedDistanceMeters: Double
    )

    fun onGpsSample(sample: GpsSample): UpdateResult {
        // Rejet des points GPS trop imprécis pour préserver la précision à 10 m près
        if (sample.accuracyMeters <= 0f || sample.accuracyMeters > maxAcceptedAccuracyMeters) {
            return UpdateResult(
                accepted = false,
                speedKmh = currentSpeedKmh,
                totalDistanceMeters = totalDistanceMeters,
                addedDistanceMeters = 0.0
            )
        }

        val prevLat = lastAcceptedLat
        val prevLon = lastAcceptedLon
        val prevTime = lastAcceptedTimeMs

        var addedMeters = 0.0
        var derivedSpeedKmh: Double? = null

        if (prevLat != null && prevLon != null && prevTime != null) {
            val dtSec = (sample.timestampMs - prevTime) / 1000.0
            if (dtSec <= 0.0) {
                return UpdateResult(
                    accepted = false,
                    speedKmh = currentSpeedKmh,
                    totalDistanceMeters = totalDistanceMeters,
                    addedDistanceMeters = 0.0
                )
            }

            // Si coupure GPS trop longue (> 5 min), on ré-ancre sans tracer une grande ligne droite artificielle
            if (dtSec > MAX_CONTINUITY_GAP_SECONDS) {
                lastAcceptedLat = sample.latitude
                lastAcceptedLon = sample.longitude
                lastAcceptedTimeMs = sample.timestampMs
                val rawSpd = ((sample.speedMps ?: 0f) * 3.6).coerceAtLeast(0.0)
                val cleanSpd = if (rawSpd < stationarySpeedThresholdKmh) 0.0 else rawSpd
                smoothedSpeedKmh = cleanSpd
                currentSpeedKmh = cleanSpd
                return UpdateResult(
                    accepted = true,
                    speedKmh = currentSpeedKmh,
                    totalDistanceMeters = totalDistanceMeters,
                    addedDistanceMeters = 0.0
                )
            }

            val stepMeters = GeoMath.haversineMeters(
                prevLat, prevLon,
                sample.latitude, sample.longitude
            )
            val impliedKmh = (stepMeters / dtSec) * 3.6

            // Rejet des sauts de téléportation GPS impossibles
            if (impliedKmh > maxPlausibleSpeedKmh) {
                return UpdateResult(
                    accepted = false,
                    speedKmh = currentSpeedKmh,
                    totalDistanceMeters = totalDistanceMeters,
                    addedDistanceMeters = 0.0
                )
            }

            derivedSpeedKmh = impliedKmh

            val reportedKmh = sample.speedMps?.let { it * 3.6 }
            val effectiveSpeedKmh = reportedKmh ?: impliedKmh

            // Anti-dérive à l'arrêt : on ne cumule la distance que si le véhicule roule réellement
            // et que le déplacement dépasse le bruit GPS minimal
            val minStepNoiseMeters = (sample.accuracyMeters * 0.25).coerceIn(1.5, 4.0)
            val isMoving = effectiveSpeedKmh >= stationarySpeedThresholdKmh &&
                (stepMeters >= minStepNoiseMeters || effectiveSpeedKmh >= 8.0)

            if (isMoving) {
                addedMeters = stepMeters
                totalDistanceMeters += addedMeters
                lastAcceptedLat = sample.latitude
                lastAcceptedLon = sample.longitude
                lastAcceptedTimeMs = sample.timestampMs
            } else {
                // On met à jour l'horodatage sans déplacer l'ancre pour éviter la dérive au feu rouge
                lastAcceptedTimeMs = sample.timestampMs
            }
        } else {
            lastAcceptedLat = sample.latitude
            lastAcceptedLon = sample.longitude
            lastAcceptedTimeMs = sample.timestampMs
        }

        val rawSpeedKmh = (sample.speedMps?.let { it * 3.6 } ?: derivedSpeedKmh ?: 0.0)
            .coerceIn(0.0, maxPlausibleSpeedKmh)

        if (rawSpeedKmh < stationarySpeedThresholdKmh) {
            smoothedSpeedKmh = 0.0
            currentSpeedKmh = 0.0
        } else {
            // Lissage léger pour un affichage automobile stable et réactif
            smoothedSpeedKmh = if (smoothedSpeedKmh == 0.0) {
                rawSpeedKmh
            } else {
                smoothedSpeedKmh * 0.30 + rawSpeedKmh * 0.70
            }
            currentSpeedKmh = smoothedSpeedKmh
        }

        return UpdateResult(
            accepted = true,
            speedKmh = currentSpeedKmh,
            totalDistanceMeters = totalDistanceMeters,
            addedDistanceMeters = addedMeters
        )
    }

    companion object {
        private const val MAX_CONTINUITY_GAP_SECONDS = 300.0
    }
}
