package com.app.deadlyloudmouthdice.presentation.roll

import kotlin.math.sqrt

/**
 * Pure shake-gesture detector (zero Android / Compose
 * imports) — the JVM-testable core of the motion feature.
 *
 * Fires at most once per shake: a fire requires the acceleration magnitude to
 * strictly exceed [thresholdMs2] AND at least [cooldownNanos] to have elapsed
 * since the previous fire (SENSOR-05 debounce — continued shaking must not
 * machine-gun rolls). Both parameters are constructor-injectable so on-device
 * UAT can recalibrate without touching the logic.
 *
 * [onSample] treats its timestamp as elapsed-realtime NANOSECONDS to match
 * `SensorEvent.timestamp` (Assumption A2); hence the default cooldown of
 * 1_000_000_000L ns == ~1000 ms. The lifecycle/sensor wiring that feeds real
 * `SensorEvent`s into [onSample] lands in a later wave — this class stays pure.
 */
class ShakeDetector(
    // 20 m/s² of linear acceleration (gravity removed) on watch and phone: at 12 the watch
    // logged rolls nobody asked for, most likely from ordinary arm movement.
    private val thresholdMs2: Float = 20f,
    private val cooldownNanos: Long = 1_000_000_000L,
) {
    // null == "never fired". A numeric sentinel (e.g. Long.MIN_VALUE) is unsafe
    // here: `timestampNanos - Long.MIN_VALUE` overflows to a negative value and
    // would spuriously suppress the very first fire.
    private var lastFireNanos: Long? = null

    /**
     * @return true iff this sample triggers a shake fire (magnitude exceeds
     *   [thresholdMs2] and the cooldown since the last fire has elapsed).
     */
    fun onSample(x: Float, y: Float, z: Float, timestampNanos: Long): Boolean {
        val magnitude = sqrt(x * x + y * y + z * z)
        if (magnitude <= thresholdMs2) return false
        val previous = lastFireNanos
        if (previous != null && timestampNanos - previous < cooldownNanos) return false
        lastFireNanos = timestampNanos
        return true
    }
}
