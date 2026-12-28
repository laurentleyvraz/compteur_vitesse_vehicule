package ch.compteurauto.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.compteurauto.app.BuildConfig
import ch.compteurauto.app.data.local.DisplayPreferences
import ch.compteurauto.app.di.AppContainer
import ch.compteurauto.app.domain.MetricFormatters
import ch.compteurauto.app.domain.SpeedometerUiState
import ch.compteurauto.app.domain.ThemeMode
import ch.compteurauto.app.domain.TrackingStatus
import ch.compteurauto.app.tracking.SpeedTrackingService
import ch.compteurauto.app.ui.theme.PauseAmber
import ch.compteurauto.app.ui.theme.ResetRed
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by container.stateHolder.state.collectAsStateWithLifecycle()
    val prefs by container.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        DisplayPreferences()
    )

    var showPermissionExplainDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (fineGranted) {
            SpeedTrackingService.start(context)
        }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val onPrimaryAction: () -> Unit = {
        when (state.status) {
            TrackingStatus.RUNNING -> SpeedTrackingService.pause(context)
            TrackingStatus.PAUSED -> {
                if (hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
                    SpeedTrackingService.resume(context)
                } else {
                    showPermissionExplainDialog = true
                }
            }
            TrackingStatus.IDLE -> {
                if (hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
                    SpeedTrackingService.start(context)
                } else {
                    showPermissionExplainDialog = true
                }
            }
        }
    }

    val onCycleTheme: () -> Unit = {
        val next = when (prefs.themeMode) {
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
        }
        scope.launch { container.preferencesRepository.setThemeMode(next) }
    }

    val onToggleKeepScreenOn: () -> Unit = {
        scope.launch { container.preferencesRepository.setKeepScreenOn(!prefs.keepScreenOn) }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Barre supérieure compacte : état GPS, maintien écran, thème clair/sombre, infos
            TopStatusBar(
                state = state,
                prefs = prefs,
                onToggleKeepScreenOn = onToggleKeepScreenOn,
                onCycleTheme = onCycleTheme,
                onOpenInfo = { showInfoDialog = true }
            )

            // Rappel discret si localisation arrière-plan non accordée (nécessaire écran éteint)
            val missingBackground = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
                !hasPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

            if (missingBackground && !isLandscape) {
                BackgroundPermissionBanner(onOpenSettings = { openAppSettings(context) })
            }

            // Zone principale compteur : adaptative Portrait / Paysage (support tableau de bord)
            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        SpeedDisplayHero(state = state, isLandscape = true)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DistanceMetricCard(
                                distanceMeters = state.distanceMeters,
                                modifier = Modifier.weight(1f)
                            )
                            AltitudeMetricCard(
                                state = state,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        ControlsBar(
                            status = state.status,
                            onPrimaryAction = onPrimaryAction,
                            onResetClick = { showResetConfirmDialog = true }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SpeedDisplayHero(state = state, isLandscape = false)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DistanceMetricCard(
                            distanceMeters = state.distanceMeters,
                            modifier = Modifier.weight(1.15f)
                        )
                        AltitudeMetricCard(
                            state = state,
                            modifier = Modifier.weight(0.85f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                ControlsBar(
                    status = state.status,
                    onPrimaryAction = onPrimaryAction,
                    onResetClick = { showResetConfirmDialog = true }
                )
            }
        }
    }

    // Dialogue d'explication avant demande de permission GPS
    if (showPermissionExplainDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionExplainDialog = false },
            title = { Text("Autorisation GPS nécessaire") },
            text = {
                Text(
                    "L'application utilise uniquement le GPS (et le baromètre s'il existe) pour afficher " +
                        "ta vitesse, la distance parcourue à 10 m près et l'altitude.\n\n" +
                        "Aucune connexion Internet, aucun historique, aucune publicité et aucun serveur : " +
                        "tout reste strictement sur ton téléphone."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showPermissionExplainDialog = false
                    val toRequest = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permissionsLauncher.launch(toRequest.toTypedArray())
                }) {
                    Text("Autoriser")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionExplainDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

    // Confirmation de remise à zéro du compteur kilométrique
    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text("Remettre les kilomètres à zéro ?") },
            text = {
                Text(
                    "Le compteur actuel (${MetricFormatters.formatDistanceKmWithUnit(state.distanceMeters)}) " +
                        "sera réinitialisé à 0,00 km. Aucun historique n'est conservé."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        SpeedTrackingService.reset(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ResetRed)
                ) {
                    Text("Remettre à zéro")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showResetConfirmDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

    // Fiche modale Confidentialité, Autorisations & Android Auto
    if (showInfoDialog) {
        PrivacyAndPermissionsDialog(
            context = context,
            hasBarometer = state.hasBarometerSensor,
            onOpenSettings = { openAppSettings(context) },
            onDismiss = { showInfoDialog = false }
        )
    }
}

@Composable
private fun TopStatusBar(
    state: SpeedometerUiState,
    prefs: DisplayPreferences,
    onToggleKeepScreenOn: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenInfo: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Pastille GPS & mode batterie
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val hasFix = state.gpsAccuracyMeters != null && state.status == TrackingStatus.RUNNING
                Icon(
                    imageVector = if (hasFix) Icons.Filled.GpsFixed else Icons.Filled.GpsNotFixed,
                    contentDescription = null,
                    tint = if (hasFix) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                val statusLabel = when {
                    state.status == TrackingStatus.PAUSED -> "En pause"
                    state.status == TrackingStatus.IDLE -> "Prêt"
                    state.isStationaryPowerSave -> "Arrêt • Éco"
                    state.gpsAccuracyMeters != null -> "GPS ±${state.gpsAccuracyMeters.toInt()} m"
                    else -> "Recherche GPS…"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Actions rapides : Écran allumé, Thème Clair/Sombre/Auto, Infos
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleKeepScreenOn) {
                Icon(
                    imageVector = if (prefs.keepScreenOn) Icons.Filled.Visibility else Icons.Filled.ScreenLockPortrait,
                    contentDescription = if (prefs.keepScreenOn) "Écran maintenu allumé" else "Extinction normale de l'écran",
                    tint = if (prefs.keepScreenOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCycleTheme) {
                Icon(
                    imageVector = when (prefs.themeMode) {
                        ThemeMode.LIGHT -> Icons.Filled.LightMode
                        ThemeMode.DARK -> Icons.Filled.DarkMode
                        ThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                    },
                    contentDescription = "Thème : ${prefs.themeMode.labelFr}",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = onOpenInfo) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = "Confidentialité et autorisations",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun BackgroundPermissionBanner(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Pour le suivi écran éteint : autorise la localisation « Toujours ».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenSettings) {
                Text("Régler")
            }
        }
    }
}

@Composable
private fun SpeedDisplayHero(
    state: SpeedometerUiState,
    isLandscape: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = MetricFormatters.formatSpeedDigits(state.speedKmh),
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = if (isLandscape) 124.sp else 132.sp,
                lineHeight = if (isLandscape) 124.sp else 134.sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
        Text(
            text = "km/h",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun DistanceMetricCard(
    distanceMeters: Double,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "DISTANCE",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = MetricFormatters.formatDistanceKmDigits(distanceMeters),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = "km",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun AltitudeMetricCard(
    state: SpeedometerUiState,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "ALT. (${state.altitudeSource.shortLabelFr.uppercase()})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = MetricFormatters.formatAltitudeDigits(state.altitudeMeters),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = "m",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ControlsBar(
    status: TrackingStatus,
    onPrimaryAction: () -> Unit,
    onResetClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val isRunning = status == TrackingStatus.RUNNING
        val primaryText = when (status) {
            TrackingStatus.RUNNING -> "PAUSE"
            TrackingStatus.PAUSED -> "REPRENDRE"
            TrackingStatus.IDLE -> "DÉMARRER"
        }
        Button(
            onClick = onPrimaryAction,
            modifier = Modifier
                .weight(1.5f)
                .height(72.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRunning) PauseAmber else MaterialTheme.colorScheme.primary
            )
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text = primaryText, style = MaterialTheme.typography.titleLarge)
        }

        OutlinedButton(
            onClick = onResetClick,
            modifier = Modifier
                .weight(1f)
                .height(72.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(text = "RAZ", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun PrivacyAndPermissionsDialog(
    context: Context,
    hasBarometer: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confidentialité & Autorisations") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "100 % hors ligne : aucune permission Internet, aucune publicité, aucun compte, aucun serveur, aucun historique enregistré.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()
                PermissionStatusLine(
                    title = "Localisation précise",
                    detail = "Mesure de la vitesse et des kilomètres (à 10 m près).",
                    granted = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    PermissionStatusLine(
                        title = "Localisation en arrière-plan",
                        detail = "Continue le comptage écran éteint ou en utilisant une autre app.",
                        granted = hasPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionStatusLine(
                        title = "Notifications",
                        detail = "Affiche le service actif en arrière-plan pour éviter sa mise en veille.",
                        granted = hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    )
                }
                HorizontalDivider()
                Text(
                    text = if (hasBarometer) {
                        "Capteur altitude : Baromètre matériel détecté (recalé automatiquement par GPS)."
                    } else {
                        "Capteur altitude : Pas de baromètre sur ce téléphone — altitude GPS lissée utilisée."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Android Auto : pour voir un APK installé manuellement sur l'écran de la voiture, " +
                        "active « Sources inconnues » dans Paramètres Android → Android Auto → Paramètres développeur.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Autonomie 9 h : règle Batterie → Non restreinte dans les paramètres de l'app.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onOpenSettings()
                onDismiss()
            }) {
                Text("Paramètres Android")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Fermer")
            }
        }
    )
}

@Composable
private fun PermissionStatusLine(
    title: String,
    detail: String,
    granted: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (granted) "OK" else "À activer",
            style = MaterialTheme.typography.labelLarge,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}

private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    context.startActivity(intent)
}
