package ch.compteurauto.app.domain

enum class TrackingStatus {
    IDLE,
    RUNNING,
    PAUSED
}

enum class AltitudeSource(val labelFr: String, val shortLabelFr: String) {
    NONE("En attente", "—"),
    GPS("Altitude GPS", "GPS"),
    BAROMETER("Baromètre", "Baro")
}

enum class ThemeMode(val labelFr: String) {
    LIGHT("Clair"),
    DARK("Sombre"),
    SYSTEM("Auto")
}

data class GpsSample(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val accuracyMeters: Float,
    val speedMps: Float?,
    val altitudeMeters: Double?,
    val verticalAccuracyMeters: Float? = null
)

data class SpeedometerUiState(
    val status: TrackingStatus = TrackingStatus.IDLE,
    val speedKmh: Double = 0.0,
    val distanceMeters: Double = 0.0,
    val altitudeMeters: Double? = null,
    val altitudeSource: AltitudeSource = AltitudeSource.NONE,
    val hasBarometerSensor: Boolean = false,
    val gpsAccuracyMeters: Float? = null,
    val isStationaryPowerSave: Boolean = false
) {
    val distanceKm: Double
        get() = distanceMeters / 1000.0
}
