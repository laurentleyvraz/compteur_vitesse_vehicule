package ch.compteurauto.app.di

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import ch.compteurauto.app.data.SpeedometerStateHolder
import ch.compteurauto.app.data.local.AppPreferencesRepository
import ch.compteurauto.app.data.local.SpeedometerDatabase

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SpeedometerDatabase = SpeedometerDatabase.build(appContext)
    val activeTripDao = database.activeTripDao()
    val preferencesRepository = AppPreferencesRepository(appContext)

    val hasBarometer: Boolean = run {
        val sm = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sm?.getDefaultSensor(Sensor.TYPE_PRESSURE) != null
    }

    val stateHolder = SpeedometerStateHolder(hasBarometerSensor = hasBarometer)
}
