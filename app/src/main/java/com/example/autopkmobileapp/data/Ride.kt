package com.example.autopkmobileapp.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rides")
data class Ride(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Epoch millis when the ride started. */
    val startedAt: Long,
    /** Ride duration in milliseconds. */
    val durationMs: Long,
    /** Total distance traveled in meters (integrated from BLE speed). */
    val distanceMeters: Float,
    /** Average speed over the ride, in mph (the BLE frame's native unit). */
    val avgSpeedMph: Float,
    /** Peak speed reached during the ride, in mph. */
    val maxSpeedMph: Float,
)
