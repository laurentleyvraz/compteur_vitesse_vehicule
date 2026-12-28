package ch.compteurauto.app

import android.app.Application
import ch.compteurauto.app.data.local.ActiveTripEntity
import ch.compteurauto.app.di.AppContainer
import ch.compteurauto.app.domain.AltitudeSource
import ch.compteurauto.app.domain.TrackingStatus
import ch.compteurauto.app.tracking.SpeedTrackingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpeedometerApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Précharge l'état persisté Room au démarrage du processus pour une reprise sans perte
        appScope.launch {
            val saved = container.activeTripDao.getState() ?: return@launch
            val status = runCatching { TrackingStatus.valueOf(saved.status) }
                .getOrDefault(TrackingStatus.IDLE)
            val source = runCatching { AltitudeSource.valueOf(saved.altitudeSource) }
                .getOrDefault(AltitudeSource.NONE)
            container.stateHolder.applyPersistedSnapshot(
                status = status,
                distanceMeters = saved.distanceMeters,
                altitudeMeters = saved.lastAltitudeM,
                altitudeSource = source
            )
            // Si le compteur tournait avant un arrêt brutal du processus, relance le suivi automatiquement
            if (status == TrackingStatus.RUNNING && SpeedTrackingService.hasLocationPermission(this@SpeedometerApplication)) {
                SpeedTrackingService.restoreAfterBoot(this@SpeedometerApplication)
            }
        }
    }

    fun resetPersistedIdleState() {
        container.stateHolder.update { current ->
            current.copy(
                speedKmh = 0.0,
                distanceMeters = 0.0
            )
        }
        appScope.launch {
            val current = container.activeTripDao.getState()
            val updated = (current ?: ActiveTripEntity()).copy(
                id = ActiveTripEntity.SINGLETON_ID,
                distanceMeters = 0.0,
                lastLat = null,
                lastLon = null,
                lastLocationTimeMs = null,
                updatedAtMs = System.currentTimeMillis()
            )
            container.activeTripDao.upsertState(updated)
        }
    }
}
