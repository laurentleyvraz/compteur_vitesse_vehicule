package ch.compteurauto.app.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ch.compteurauto.app.MainActivity
import ch.compteurauto.app.R
import ch.compteurauto.app.SpeedometerApplication
import ch.compteurauto.app.data.local.ActiveTripEntity
import ch.compteurauto.app.domain.AdaptiveGpsPolicy
import ch.compteurauto.app.domain.AltitudeFusionFilter
import ch.compteurauto.app.domain.AltitudeSource
import ch.compteurauto.app.domain.GpsSample
import ch.compteurauto.app.domain.MetricFormatters
import ch.compteurauto.app.domain.OdometerEngine
import ch.compteurauto.app.domain.TrackingStatus
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class SpeedTrackingService : Service(), SensorEventListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var sensorManager: SensorManager? = null
    private var pressureSensor: Sensor? = null

    private val odometer = OdometerEngine()
    private val gpsPolicy = AdaptiveGpsPolicy()
    private lateinit var altitudeFilter: AltitudeFusionFilter

    private var currentStatus: TrackingStatus = TrackingStatus.IDLE
    private var currentAltitudeM: Double? = null
    private var currentAltitudeSource: AltitudeSource = AltitudeSource.NONE
    private var isLocationActive: Boolean = false
    private var isRestoredFromDb: Boolean = false

    private var lastPersistTimeMs: Long = 0L
    private var lastPersistedDistanceM: Double = -1.0
    private var lastNotificationTimeMs: Long = 0L
    private var lastBaroProcessMs: Long = 0L

    private val container
        get() = (application as SpeedometerApplication).container

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            if (currentStatus != TrackingStatus.RUNNING) return
            val loc = result.lastLocation ?: return

            val sample = GpsSample(
                latitude = loc.latitude,
                longitude = loc.longitude,
                timestampMs = loc.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
                accuracyMeters = loc.accuracy,
                speedMps = if (loc.hasSpeed()) loc.speed else null,
                altitudeMeters = if (loc.hasAltitude()) loc.altitude else null,
                verticalAccuracyMeters = if (loc.hasVerticalAccuracy()) loc.verticalAccuracyMeters else null
            )

            val update = odometer.onGpsSample(sample)

            if (sample.altitudeMeters != null) {
                val (alt, src) = altitudeFilter.onGpsAltitude(
                    gpsAltitudeM = sample.altitudeMeters,
                    horizontalAccuracyM = sample.accuracyMeters,
                    verticalAccuracyM = sample.verticalAccuracyMeters
                )
                currentAltitudeM = alt
                currentAltitudeSource = src
            }

            val now = System.currentTimeMillis()
            val cadenceChanged = gpsPolicy.evaluate(update.speedKmh, now)
            if (cadenceChanged && isLocationActive) {
                requestLocationUpdates(powerSave = gpsPolicy.isPowerSaveMode)
            }

            publishUiState(accuracyMeters = sample.accuracyMeters)
            maybeUpdateNotification(force = false)
            maybePersistToRoom(force = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        pressureSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE)
        altitudeFilter = AltitudeFusionFilter(hasBarometer = pressureSensor != null)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureRestoredFromRoom()

        when (intent?.action) {
            ACTION_START, ACTION_RESUME -> handleStartOrResume()
            ACTION_RESTORE_AFTER_BOOT -> {
                if (currentStatus == TrackingStatus.RUNNING) {
                    handleStartOrResume()
                } else {
                    stopSelf()
                }
            }
            ACTION_PAUSE -> handlePause()
            ACTION_RESET -> handleReset()
            ACTION_STOP -> handleStop()
            null -> {
                // Redémarrage automatique par Android (START_STICKY) après arrêt mémoire
                if (currentStatus == TrackingStatus.RUNNING) {
                    handleStartOrResume()
                } else {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Sauvegarde immédiate si l'utilisateur balaye l'app dans les récents
        persistStateBlocking()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopLocationUpdates()
        stopBarometer()
        persistStateBlocking()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_PRESSURE) return
        if (currentStatus != TrackingStatus.RUNNING) return

        val now = System.currentTimeMillis()
        if (now - lastBaroProcessMs < BARO_THROTTLE_MS) return
        lastBaroProcessMs = now

        val pressureHpa = event.values.firstOrNull() ?: return
        val result = altitudeFilter.onPressureSample(pressureHpa) ?: return
        currentAltitudeM = result.first
        currentAltitudeSource = result.second
        publishUiState(accuracyMeters = container.stateHolder.state.value.gpsAccuracyMeters)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun ensureRestoredFromRoom() {
        if (isRestoredFromDb) return
        isRestoredFromDb = true

        val saved = runBlocking(Dispatchers.IO) {
            container.activeTripDao.getState()
        }
        if (saved != null) {
            currentStatus = runCatching { TrackingStatus.valueOf(saved.status) }
                .getOrDefault(TrackingStatus.IDLE)
            odometer.restore(
                distanceMeters = saved.distanceMeters,
                lastLat = saved.lastLat,
                lastLon = saved.lastLon,
                lastTimeMs = saved.lastLocationTimeMs
            )
            currentAltitudeM = saved.lastAltitudeM
            currentAltitudeSource = runCatching { AltitudeSource.valueOf(saved.altitudeSource) }
                .getOrDefault(AltitudeSource.NONE)
            altitudeFilter.restoreState(
                lastAltitudeM = saved.lastAltitudeM,
                savedOffsetM = saved.barometerOffsetM
            )
            lastPersistedDistanceM = saved.distanceMeters
            publishUiState(accuracyMeters = null)
        }
    }

    private fun handleStartOrResume() {
        if (!hasLocationPermission(this)) {
            currentStatus = TrackingStatus.IDLE
            publishUiState(accuracyMeters = null)
            stopSelf()
            return
        }

        val wasPaused = currentStatus == TrackingStatus.PAUSED
        if (wasPaused) {
            odometer.breakContinuity()
        }
        currentStatus = TrackingStatus.RUNNING
        gpsPolicy.reset()

        startForegroundCompat(buildNotification())
        startBarometer()
        requestLocationUpdates(powerSave = false)
        publishUiState(accuracyMeters = container.stateHolder.state.value.gpsAccuracyMeters)
        maybePersistToRoom(force = true)
    }

    private fun handlePause() {
        currentStatus = TrackingStatus.PAUSED
        odometer.breakContinuity()
        gpsPolicy.reset()
        stopLocationUpdates()
        stopBarometer()

        publishUiState(accuracyMeters = null)
        maybePersistToRoom(force = true)
        maybeUpdateNotification(force = true)
    }

    private fun handleReset() {
        odometer.reset()
        gpsPolicy.reset()
        lastPersistedDistanceM = -1.0

        publishUiState(accuracyMeters = container.stateHolder.state.value.gpsAccuracyMeters)
        maybePersistToRoom(force = true)
        if (currentStatus == TrackingStatus.RUNNING || currentStatus == TrackingStatus.PAUSED) {
            maybeUpdateNotification(force = true)
        } else {
            stopSelf()
        }
    }

    private fun handleStop() {
        currentStatus = TrackingStatus.IDLE
        odometer.breakContinuity()
        stopLocationUpdates()
        stopBarometer()
        publishUiState(accuracyMeters = null)
        persistStateBlocking()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startBarometer() {
        val sensor = pressureSensor ?: return
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    private fun stopBarometer() {
        sensorManager?.unregisterListener(this)
    }

    @SuppressLint("MissingPermission")
    private fun requestLocationUpdates(powerSave: Boolean) {
        if (!hasLocationPermission(this)) return

        fusedLocationClient.removeLocationUpdates(locationCallback)

        val request = if (powerSave) {
            LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                AdaptiveGpsPolicy.POWER_SAVE_INTERVAL_MS
            )
                .setMinUpdateIntervalMillis(AdaptiveGpsPolicy.POWER_SAVE_MIN_INTERVAL_MS)
                .setMinUpdateDistanceMeters(AdaptiveGpsPolicy.POWER_SAVE_MIN_DISTANCE_M)
                .build()
        } else {
            LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                AdaptiveGpsPolicy.ACTIVE_INTERVAL_MS
            )
                .setMinUpdateIntervalMillis(AdaptiveGpsPolicy.ACTIVE_MIN_INTERVAL_MS)
                .build()
        }

        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        isLocationActive = true
    }

    private fun stopLocationUpdates() {
        if (isLocationActive) {
            fusedLocationClient.removeLocationUpdates(locationCallback)
            isLocationActive = false
        }
    }

    private fun publishUiState(accuracyMeters: Float?) {
        container.stateHolder.update { prev ->
            prev.copy(
                status = currentStatus,
                speedKmh = if (currentStatus == TrackingStatus.RUNNING) odometer.currentSpeedKmh else 0.0,
                distanceMeters = odometer.totalDistanceMeters,
                altitudeMeters = currentAltitudeM,
                altitudeSource = currentAltitudeSource,
                hasBarometerSensor = pressureSensor != null,
                gpsAccuracyMeters = accuracyMeters,
                isStationaryPowerSave = currentStatus == TrackingStatus.RUNNING && gpsPolicy.isPowerSaveMode
            )
        }
    }

    private fun maybePersistToRoom(force: Boolean) {
        val now = System.currentTimeMillis()
        val distDelta = kotlin.math.abs(odometer.totalDistanceMeters - lastPersistedDistanceM)
        if (!force && (now - lastPersistTimeMs < ROOM_FLUSH_INTERVAL_MS || distDelta < 5.0)) {
            return
        }
        lastPersistTimeMs = now
        lastPersistedDistanceM = odometer.totalDistanceMeters

        val entity = buildEntity(now)
        serviceScope.launch {
            container.activeTripDao.upsertState(entity)
        }
    }

    private fun persistStateBlocking() {
        val now = System.currentTimeMillis()
        val entity = buildEntity(now)
        runBlocking(Dispatchers.IO) {
            container.activeTripDao.upsertState(entity)
        }
    }

    private fun buildEntity(nowMs: Long): ActiveTripEntity {
        return ActiveTripEntity(
            id = ActiveTripEntity.SINGLETON_ID,
            status = currentStatus.name,
            distanceMeters = odometer.totalDistanceMeters,
            lastLat = odometer.lastAcceptedLat,
            lastLon = odometer.lastAcceptedLon,
            lastLocationTimeMs = odometer.lastAcceptedTimeMs,
            lastAltitudeM = currentAltitudeM,
            altitudeSource = currentAltitudeSource.name,
            barometerOffsetM = altitudeFilter.currentOffsetMeters,
            updatedAtMs = nowMs
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Suivi compteur de vitesse",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Affiche la vitesse, la distance et l'altitude pendant le suivi écran éteint."
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun maybeUpdateNotification(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationTimeMs < NOTIFICATION_THROTTLE_MS) return
        lastNotificationTimeMs = now

        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleAction = if (currentStatus == TrackingStatus.RUNNING) ACTION_PAUSE else ACTION_RESUME
        val toggleLabel = if (currentStatus == TrackingStatus.RUNNING) "Pause" else "Reprendre"
        val togglePending = PendingIntent.getService(
            this,
            1,
            Intent(this, SpeedTrackingService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val resetPending = PendingIntent.getService(
            this,
            2,
            Intent(this, SpeedTrackingService::class.java).setAction(ACTION_RESET),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val speedText = if (currentStatus == TrackingStatus.RUNNING) {
            "${MetricFormatters.formatSpeedDigits(odometer.currentSpeedKmh)} km/h"
        } else {
            "En pause"
        }
        val distText = MetricFormatters.formatDistanceKmWithUnit(odometer.totalDistanceMeters)
        val altText = MetricFormatters.formatAltitudeMeters(currentAltitudeM)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_speed_notification)
            .setContentTitle("$speedText • $distText")
            .setContentText("Altitude : $altText (${currentAltitudeSource.shortLabelFr})")
            .setOngoing(currentStatus == TrackingStatus.RUNNING)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openAppIntent)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, "RAZ", resetPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "compteur_vitesse_tracking"
        private const val NOTIFICATION_ID = 4201
        private const val ROOM_FLUSH_INTERVAL_MS = 5_000L
        private const val NOTIFICATION_THROTTLE_MS = 2_000L
        private const val BARO_THROTTLE_MS = 1_000L

        const val ACTION_START = "ch.compteurauto.app.action.START"
        const val ACTION_PAUSE = "ch.compteurauto.app.action.PAUSE"
        const val ACTION_RESUME = "ch.compteurauto.app.action.RESUME"
        const val ACTION_RESET = "ch.compteurauto.app.action.RESET"
        const val ACTION_STOP = "ch.compteurauto.app.action.STOP"
        const val ACTION_RESTORE_AFTER_BOOT = "ch.compteurauto.app.action.RESTORE_AFTER_BOOT"

        fun hasLocationPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun start(context: Context) {
            val intent = Intent(context, SpeedTrackingService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, SpeedTrackingService::class.java).setAction(ACTION_PAUSE)
            runCatching { context.startService(intent) }
        }

        fun resume(context: Context) {
            val intent = Intent(context, SpeedTrackingService::class.java).setAction(ACTION_RESUME)
            ContextCompat.startForegroundService(context, intent)
        }

        fun reset(context: Context) {
            val app = context.applicationContext as? SpeedometerApplication
            val currentState = app?.container?.stateHolder?.state?.value
            if (currentState?.status == TrackingStatus.IDLE && app != null) {
                app.resetPersistedIdleState()
                return
            }
            val intent = Intent(context, SpeedTrackingService::class.java).setAction(ACTION_RESET)
            val started = runCatching { context.startService(intent) }.isSuccess
            if (!started && app != null) {
                app.resetPersistedIdleState()
            }
        }

        fun restoreAfterBoot(context: Context) {
            val intent = Intent(context, SpeedTrackingService::class.java).setAction(ACTION_RESTORE_AFTER_BOOT)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
