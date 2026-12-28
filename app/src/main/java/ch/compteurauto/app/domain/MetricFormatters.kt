package ch.compteurauto.app.domain

import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object MetricFormatters {
    private val localeFr = Locale.FRANCE

    /**
     * Vitesse numérique entière façon compteur automobile (ex. "84").
     */
    fun formatSpeedDigits(speedKmh: Double): String {
        val clamped = speedKmh.coerceAtLeast(0.0)
        return clamped.roundToInt().toString()
    }

    /**
     * Distance en kilomètres avec précision exacte à 10 mètres près (0,01 km = 10 m).
     * Exemple : 12345 m -> "12,35" (ou "12,35 km" avec formatDistanceKmWithUnit).
     */
    fun formatDistanceKmDigits(distanceMeters: Double): String {
        val safeMeters = distanceMeters.coerceAtLeast(0.0)
        // Arrondi au pas de 10 m (centième de kilomètre)
        val hundredthsKm = (safeMeters / 10.0).roundToLong()
        val kmRounded = hundredthsKm / 100.0
        return String.format(localeFr, "%.2f", kmRounded)
    }

    fun formatDistanceKmWithUnit(distanceMeters: Double): String =
        "${formatDistanceKmDigits(distanceMeters)} km"

    /**
     * Altitude entière en mètres (ex. "542 m" ou "— m").
     */
    fun formatAltitudeMeters(altitudeMeters: Double?): String {
        if (altitudeMeters == null) return "— m"
        return "${altitudeMeters.roundToInt()} m"
    }

    fun formatAltitudeDigits(altitudeMeters: Double?): String {
        if (altitudeMeters == null) return "—"
        return altitudeMeters.roundToInt().toString()
    }
}
