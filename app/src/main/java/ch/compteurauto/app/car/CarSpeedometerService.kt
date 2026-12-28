package ch.compteurauto.app.car

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import ch.compteurauto.app.SpeedometerApplication
import ch.compteurauto.app.domain.MetricFormatters
import ch.compteurauto.app.domain.SpeedometerUiState
import ch.compteurauto.app.domain.TrackingStatus
import ch.compteurauto.app.tracking.SpeedTrackingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class CarSpeedometerService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        // Autorise les unités Android Auto et le Desktop Head Unit (APK personnel)
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return SpeedometerCarSession()
    }
}

class SpeedometerCarSession : Session() {

    private var activeScreen: CarSpeedometerScreen? = null

    override fun onCreateScreen(intent: Intent): Screen {
        val screen = CarSpeedometerScreen(carContext)
        activeScreen = screen
        return screen
    }

    override fun onCarConfigurationChanged(newConfiguration: Configuration) {
        super.onCarConfigurationChanged(newConfiguration)
        // Redessine immédiatement quand la voiture bascule entre mode jour et mode nuit (phares)
        activeScreen?.redrawNow()
    }
}

class CarSpeedometerScreen(carContext: CarContext) : Screen(carContext) {

    private val app: SpeedometerApplication
        get() = carContext.applicationContext as SpeedometerApplication

    private val screenScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateCollectJob: Job? = null

    private val surfaceLock = Any()
    private var surfaceContainer: SurfaceContainer? = null
    private var visibleArea: Rect = Rect()
    private var stableArea: Rect = Rect()

    private var latestState: SpeedometerUiState = app.container.stateHolder.state.value
    private var lastTemplateStatus: TrackingStatus = latestState.status

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
            synchronized(surfaceLock) {
                this@CarSpeedometerScreen.surfaceContainer = surfaceContainer
            }
            redrawNow()
        }

        override fun onVisibleAreaChanged(visibleArea: Rect) {
            synchronized(surfaceLock) {
                this@CarSpeedometerScreen.visibleArea = Rect(visibleArea)
            }
            redrawNow()
        }

        override fun onStableAreaChanged(stableArea: Rect) {
            synchronized(surfaceLock) {
                this@CarSpeedometerScreen.stableArea = Rect(stableArea)
            }
            redrawNow()
        }

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
            synchronized(surfaceLock) {
                this@CarSpeedometerScreen.surfaceContainer = null
            }
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
            }

            override fun onStart(owner: LifecycleOwner) {
                // Démarre automatiquement le compteur à la connexion Android Auto si autorisé et à l'arrêt initial
                if (latestState.status == TrackingStatus.IDLE &&
                    SpeedTrackingService.hasLocationPermission(carContext)
                ) {
                    SpeedTrackingService.start(carContext)
                }

                stateCollectJob?.cancel()
                stateCollectJob = screenScope.launch {
                    app.container.stateHolder.state.collect { state ->
                        val statusChanged = state.status != lastTemplateStatus
                        latestState = state
                        redrawNow()
                        if (statusChanged) {
                            lastTemplateStatus = state.status
                            invalidate()
                        }
                    }
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                stateCollectJob?.cancel()
                stateCollectJob = null
            }

            override fun onDestroy(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
                synchronized(surfaceLock) {
                    surfaceContainer = null
                }
                screenScope.cancel()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val status = latestState.status
        lastTemplateStatus = status

        val primaryLabel = when (status) {
            TrackingStatus.RUNNING -> "Pause"
            TrackingStatus.PAUSED -> "Reprendre"
            TrackingStatus.IDLE -> "Démarrer"
        }

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(primaryLabel)
                    .setOnClickListener {
                        if (!SpeedTrackingService.hasLocationPermission(carContext)) {
                            CarToast.makeText(
                                carContext,
                                "Autorisez le GPS sur le téléphone",
                                CarToast.LENGTH_LONG
                            ).show()
                        } else {
                            when (latestState.status) {
                                TrackingStatus.RUNNING -> SpeedTrackingService.pause(carContext)
                                TrackingStatus.PAUSED -> SpeedTrackingService.resume(carContext)
                                TrackingStatus.IDLE -> SpeedTrackingService.start(carContext)
                            }
                        }
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("RAZ")
                    .setOnClickListener {
                        SpeedTrackingService.reset(carContext)
                        CarToast.makeText(
                            carContext,
                            "Compteur remis à zéro",
                            CarToast.LENGTH_SHORT
                        ).show()
                    }
                    .build()
            )
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(actionStrip)
            .build()
    }

    fun redrawNow() {
        val state = latestState
        val isDark = carContext.isDarkMode

        synchronized(surfaceLock) {
            val sc = surfaceContainer ?: return
            val surface = sc.surface ?: return
            if (!surface.isValid) return

            val canvas: Canvas = try {
                surface.lockCanvas(null)
            } catch (_: Exception) {
                return
            }

            try {
                drawSpeedometerCanvas(canvas, sc.width, sc.height, state, isDark)
            } finally {
                try {
                    surface.unlockCanvasAndPost(canvas)
                } catch (_: Exception) {
                    // Surface libérée entre-temps
                }
            }
        }
    }

    private fun drawSpeedometerCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        state: SpeedometerUiState,
        isDark: Boolean
    ) {
        val bgColor = if (isDark) Color.parseColor("#080C12") else Color.parseColor("#FFFFFF")
        val cardColor = if (isDark) Color.parseColor("#141C28") else Color.parseColor("#F1F5F9")
        val primaryText = if (isDark) Color.parseColor("#FFFFFF") else Color.parseColor("#0A0F1A")
        val secondaryText = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val accentColor = if (isDark) Color.parseColor("#38BDF8") else Color.parseColor("#0B3D91")
        val pauseColor = if (isDark) Color.parseColor("#F59E0B") else Color.parseColor("#D97706")

        canvas.drawColor(bgColor)

        val safeRect = when {
            !stableArea.isEmpty -> Rect(stableArea)
            !visibleArea.isEmpty -> Rect(visibleArea)
            else -> Rect(0, 0, width, height)
        }

        val padH = (safeRect.width() * 0.04f).coerceAtLeast(24f)
        val padV = (safeRect.height() * 0.04f).coerceAtLeast(16f)
        val left = safeRect.left + padH
        val right = safeRect.right - padH
        val top = safeRect.top + padV
        val bottom = safeRect.bottom - padV
        val contentW = (right - left).coerceAtLeast(200f)
        val contentH = (bottom - top).coerceAtLeast(160f)
        val centerX = left + contentW / 2f

        // 1. Bandeau d'état discret en haut
        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (state.status == TrackingStatus.PAUSED) pauseColor else accentColor
            textSize = (contentH * 0.055f).coerceIn(18f, 34f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val statusText = when (state.status) {
            TrackingStatus.RUNNING -> {
                val acc = state.gpsAccuracyMeters?.let { " • GPS ±${it.toInt()} m" }.orEmpty()
                "EN ROUTE$acc"
            }
            TrackingStatus.PAUSED -> "EN PAUSE"
            TrackingStatus.IDLE -> "PRÊT"
        }
        val statusY = top + statusPaint.textSize
        canvas.drawText(statusText, centerX, statusY, statusPaint)

        // 2. Vitesse géante au centre
        val speedDigits = MetricFormatters.formatSpeedDigits(state.speedKmh)
        val speedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = (contentH * 0.45f).coerceIn(72f, 240f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = (contentH * 0.085f).coerceIn(22f, 48f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val speedBaselineY = top + contentH * 0.50f
        canvas.drawText(speedDigits, centerX, speedBaselineY, speedPaint)
        canvas.drawText("km/h", centerX, speedBaselineY + unitPaint.textSize * 1.15f, unitPaint)

        // 3. Deux cartes en bas : Distance (0,00 km) & Altitude (m + Baro/GPS)
        val cardTop = bottom - contentH * 0.28f
        val cardBottom = bottom
        val gap = 20f
        val halfW = (contentW - gap) / 2f

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardColor
            style = Paint.Style.FILL
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = (contentH * 0.052f).coerceIn(16f, 28f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val metricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = (contentH * 0.115f).coerceIn(28f, 64f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
        }

        // Carte Distance
        val distRect = RectF(left, cardTop, left + halfW, cardBottom)
        canvas.drawRoundRect(distRect, 20f, 20f, cardPaint)
        canvas.drawText(
            "DISTANCE",
            distRect.centerX(),
            distRect.top + (distRect.height() * 0.34f),
            labelPaint
        )
        canvas.drawText(
            MetricFormatters.formatDistanceKmWithUnit(state.distanceMeters),
            distRect.centerX(),
            distRect.top + (distRect.height() * 0.78f),
            metricPaint
        )

        // Carte Altitude
        val altRect = RectF(left + halfW + gap, cardTop, right, cardBottom)
        canvas.drawRoundRect(altRect, 20f, 20f, cardPaint)
        val altLabel = "ALTITUDE (${state.altitudeSource.shortLabelFr.uppercase()})"
        canvas.drawText(
            altLabel,
            altRect.centerX(),
            altRect.top + (altRect.height() * 0.34f),
            labelPaint
        )
        canvas.drawText(
            MetricFormatters.formatAltitudeMeters(state.altitudeMeters),
            altRect.centerX(),
            altRect.top + (altRect.height() * 0.78f),
            metricPaint
        )
    }
}
