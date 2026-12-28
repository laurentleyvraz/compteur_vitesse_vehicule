package ch.compteurauto.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ActiveTripEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SpeedometerDatabase : RoomDatabase() {
    abstract fun activeTripDao(): ActiveTripDao

    companion object {
        fun build(context: Context): SpeedometerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SpeedometerDatabase::class.java,
                "compteur_vitesse_state.db"
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
