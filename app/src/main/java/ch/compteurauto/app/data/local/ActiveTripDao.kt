package ch.compteurauto.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ActiveTripDao {

    @Query("SELECT * FROM active_trip_state WHERE id = 1")
    fun observeState(): Flow<ActiveTripEntity?>

    @Query("SELECT * FROM active_trip_state WHERE id = 1")
    suspend fun getState(): ActiveTripEntity?

    @Upsert
    suspend fun upsertState(state: ActiveTripEntity)
}
