package ch.compteurauto.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Table unique contenant uniquement l'état instantané du compteur courant (ligne id = 1).
 * Sert exclusivement à la reprise sans perte après arrêt de l'application ou redémarrage du téléphone.
 * Aucun historique et aucun enregistrement de trajets ne sont conservés.
 */
@Entity(tableName = "active_trip_state")
data class ActiveTripEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "status")
    val status: String = "IDLE",
    @ColumnInfo(name = "distance_meters")
    val distanceMeters: Double = 0.0,
    @ColumnInfo(name = "last_lat")
    val lastLat: Double? = null,
    @ColumnInfo(name = "last_lon")
    val lastLon: Double? = null,
    @ColumnInfo(name = "last_location_time_ms")
    val lastLocationTimeMs: Long? = null,
    @ColumnInfo(name = "last_altitude_m")
    val lastAltitudeM: Double? = null,
    @ColumnInfo(name = "altitude_source")
    val altitudeSource: String = "NONE",
    @ColumnInfo(name = "barometer_offset_m")
    val barometerOffsetM: Double? = null,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
