package ch.compteurauto.app.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ch.compteurauto.app.SpeedometerApplication
import ch.compteurauto.app.domain.TrackingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Relance automatiquement le suivi GPS sans perte après un redémarrage du téléphone
 * uniquement si le compteur était en cours d'exécution avant l'arrêt.
 */
class BootRecoveryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        if (!SpeedTrackingService.hasLocationPermission(context)) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? SpeedometerApplication ?: return@launch
                val saved = app.container.activeTripDao.getState() ?: return@launch
                if (saved.status == TrackingStatus.RUNNING.name) {
                    SpeedTrackingService.restoreAfterBoot(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
