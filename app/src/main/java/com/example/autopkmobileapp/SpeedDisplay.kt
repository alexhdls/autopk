package com.example.autopkmobileapp

enum class SpeedDisplay {
    DIGITAL,
    GAUGE,
}

enum class SpeedUnit {
    KMH,
    MPH;

    val label: String
        get() = when (this) {
            KMH -> "km/h"
            MPH -> "mph"
        }
}

/** Convert a raw BLE speed value (assumed mph, matching current firmware) to [unit]. */
fun convertSpeed(rawMph: Float, unit: SpeedUnit): Float = when (unit) {
    SpeedUnit.MPH -> rawMph
    SpeedUnit.KMH -> rawMph * 1.609344f
}

/** Convert a distance in meters to the preferred unit's display value. */
fun displayDistance(meters: Float, unit: SpeedUnit): Float = when (unit) {
    SpeedUnit.KMH -> meters / 1000f
    SpeedUnit.MPH -> meters / 1609.344f
}

fun distanceUnitLabel(unit: SpeedUnit): String = when (unit) {
    SpeedUnit.KMH -> "km"
    SpeedUnit.MPH -> "mi"
}
