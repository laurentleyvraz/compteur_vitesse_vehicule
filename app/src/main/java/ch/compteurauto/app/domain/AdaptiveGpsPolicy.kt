package ch.compteurauto.app.domain

/**
 * Politique de cadence GPS optimisée pour tenir 9 heures sur batterie :
 * - En mouvement : 1 mesure/seconde (précision optimale)
 * - À l'arrêt prolongé (>= 30 s sous 2 km/h) : passage automatique en mode économique (6 s)
 * - Dès reprise du mouvement (>= 3 km/h) : retour instantané à 1 s
 */
class AdaptiveGpsPolicy(
    private val stationaryDelayMs: Long = 30_000L,
    private val stationaryThresholdKmh: Double = 2.0,
    private val resumeMovementThresholdKmh: Double = 3.0
) {
    private var stationarySinceMs: Long? = null
    var isPowerSaveMode: Boolean = false
        private set

    fun reset() {
        stationarySinceMs = null
        isPowerSaveMode = false
    }

    /**
     * Retourne true si la cadence GPS doit changer (passage en mode éco ou retour actif).
     */
    fun evaluate(speedKmh: Double, nowMs: Long): Boolean {
        val previous = isPowerSaveMode
        if (speedKmh >= resumeMovementThresholdKmh) {
            stationarySinceMs = null
            isPowerSaveMode = false
        } else if (speedKmh < stationaryThresholdKmh) {
            val since = stationarySinceMs
            if (since == null) {
                stationarySinceMs = nowMs
            } else if (nowMs - since >= stationaryDelayMs) {
                isPowerSaveMode = true
            }
        }
        return isPowerSaveMode != previous
    }

    companion object {
        const val ACTIVE_INTERVAL_MS = 1_000L
        const val ACTIVE_MIN_INTERVAL_MS = 750L
        const val POWER_SAVE_INTERVAL_MS = 6_000L
        const val POWER_SAVE_MIN_INTERVAL_MS = 2_000L
        const val POWER_SAVE_MIN_DISTANCE_M = 3f
    }
}
