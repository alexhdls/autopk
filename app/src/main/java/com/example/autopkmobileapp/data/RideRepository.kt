package com.example.autopkmobileapp.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

class RideRepository(private val dao: RideDao) {
    fun observeAll(): Flow<List<Ride>> = dao.observeAll()
    suspend fun insert(ride: Ride): Long = dao.insert(ride)
    suspend fun deleteAll() = dao.deleteAll()

    companion object {
        @Volatile
        private var INSTANCE: RideRepository? = null

        fun get(context: Context): RideRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RideRepository(AppDatabase.get(context).rideDao())
                    .also { INSTANCE = it }
            }
        }
    }
}
