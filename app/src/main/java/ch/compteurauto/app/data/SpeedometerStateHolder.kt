package ch.compteurauto.app.data

import ch.compteurauto.app.domain.AltitudeSource
import ch.compteurauto.app.domain.SpeedometerUiState
import ch.compteurauto.app.domain.TrackingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Source de vérité unique en mémoire partagée entre :
 * - SpeedTrackingService (GPS + Baromètre)
 * - Écran Compose Accueil (Téléphone)
 * - CarSpeedometerScreen (Android Auto Option A)
 */
class SpeedometerStateHolder(hasBarometerSensor: Boolean) {

    private val _state = MutableStateFlow(
        SpeedometerUiState(hasBarometerSensor = hasBarometerSensor)
    )
    val state: StateFlow<SpeedometerUiState> = _state.asStateFlow()

    fun update(transform: (SpeedometerUiState) -> SpeedometerUiState) {
        _state.update(transform)
    }

    fun applyPersistedSnapshot(
        status: TrackingStatus,
        distanceMeters: Double,
        altitudeMeters: Double?,
        altitudeSource: AltitudeSource
    ) {
        _state.update { current ->
            current.copy(
                status = status,
                distanceMeters = distanceMeters,
                altitudeMeters = altitudeMeters ?: current.altitudeMeters,
                altitudeSource = if (altitudeMeters != null) altitudeSource else current.altitudeSource
            )
        }
    }
}
