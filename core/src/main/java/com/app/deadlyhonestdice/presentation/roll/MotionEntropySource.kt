package com.app.deadlyhonestdice.presentation.roll

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import java.security.MessageDigest

/**
 * The phase's sole Android-framework holder: owns the
 * [SensorManager], the long-lived lock-guarded entropy [pool], and the pure
 * [ShakeDetector]. Kept OUT of the ViewModel so the providers stay unit-testable
 * (Anti-pattern: "SensorManager in the ViewModel").
 *
 * One `TYPE_LINEAR_ACCELERATION` stream funnels into TWO consumers per event:
 *  1. the sample float-bytes fold into the pool [MessageDigest] (SENSOR-03), and
 *  2. the same sample feeds [detector]; a fire invokes the captured `onShake`
 *     (SENSOR-01 source).
 *
 * **Concurrency:** the pool digest is a shared, long-lived
 * mutable touched by [onSensorChanged] → [MessageDigest.update] and by the Compose
 * effects → [snapshotPool]/[resetPool] → [MessageDigest.digest]. [register] delivers
 * events on the MAIN thread via a [Handler] (M-01/M-02 fix), so both touches now run on
 * the main thread; the single [synchronized] on [poolLock] is RETAINED as a correctness
 * guard — [MessageDigest] is not thread-safe, and the lock keeps the pool correct even if
 * the delivery thread ever changes. Unlike `HashUtils`'s fresh-per-call fix, the pool
 * cannot be re-created per touch. The final `SHA-256(floor ‖ pool)` mix
 * (`MotionClientSeedProvider`, 03-01) runs on a fresh unshared digest and needs no lock.
 *
 * **SENSOR-04 null guard:** on watches where the fused
 * `getDefaultSensor(TYPE_LINEAR_ACCELERATION)` is null, [register] registers NO
 * listener and returns false; the app degrades to SecureRandom-only entropy and
 * never crashes. Uses `TYPE_LINEAR_ACCELERATION` directly (the platform removes
 * gravity) — no manual low-pass filter, no `TYPE_ACCELEROMETER`.
 */
class MotionEntropySource(
    private val detector: ShakeDetector = ShakeDetector(),
) {
    private var manager: SensorManager? = null
    private var sensor: Sensor? = null

    // Captured at register() time; the listener fires it on a detected shake.
    private var onShake: (() -> Unit)? = null

    private val poolLock = Any()
    // Long-lived, shared across the sensor and main threads — every access is
    // lock-guarded (Pitfall 1). `var` because resetPool() re-inits it.
    private var pool: MessageDigest = MessageDigest.getInstance("SHA-256")

    /**
     * Obtains the [SensorManager] and the linear-acceleration [Sensor]. When the
     * sensor is null (SENSOR-04) NO listener is registered and this returns
     * false. Otherwise the listener is registered at [SensorManager.SENSOR_DELAY_GAME]
     * and this returns true.
     *
     * @param onShake invoked once each time the [detector] fires on a sample.
     * @return true iff a linear-accel sensor was found and the listener registered.
     */
    fun register(context: Context, onShake: () -> Unit): Boolean {
        val mgr = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val s = mgr.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: return false // SENSOR-04 — no sensor: register nothing, degrade gracefully.
        manager = mgr
        sensor = s
        this.onShake = onShake
        // Deliver events on the MAIN thread (M-01/M-02 fix): onSensorChanged — and thus
        // the onShake → RollViewModel.onRoll() it fires — is a main-thread-only path, so a
        // main Handler removes the sensor-thread check-then-act race and the onShake
        // visibility hazard. The pool fold is trivial (3 digest.update per event) and the
        // poolLock is retained as a correctness guard regardless of delivery thread.
        mgr.registerListener(listener, s, SensorManager.SENSOR_DELAY_GAME, Handler(Looper.getMainLooper()))
        return true
    }

    /**
     * Unregisters the listener and clears the manager/sensor/callback. Idempotent
     * (SENSOR-05): safe to call even if [register] never succeeded — the
     * platform's `unregisterListener` tolerates an unregistered listener and the
     * null-safe call skips when there is no manager.
     */
    fun unregister() {
        manager?.unregisterListener(listener)
        manager = null
        sensor = null
        onShake = null
    }

    /**
     * Snapshots the pool: returns exactly 32 bytes and RESETS the pool
     * (`MessageDigest.digest()` re-initializes the instance = fresh-pool-per-cycle,
     * Pitfall 2). Lock-guarded — this runs on the main thread while the sensor
     * thread may be folding samples.
     */
    fun snapshotPool(): ByteArray = synchronized(poolLock) { pool.digest() }

    /**
     * Re-initializes the pool digest inside the lock — used at the Committed
     * transition (03-03) so only post-commit motion is ever folded.
     */
    fun resetPool() {
        synchronized(poolLock) {
            pool = MessageDigest.getInstance("SHA-256")
        }
    }

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            // Consumer 1: fold the sample into the shared pool (lock-guarded).
            synchronized(poolLock) {
                pool.update(floatBytes(x))
                pool.update(floatBytes(y))
                pool.update(floatBytes(z))
            }
            // Consumer 2: drive the shake detector; fire once on a detected shake.
            if (detector.onSample(x, y, z, event.timestamp)) {
                onShake?.invoke()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
}

/**
 * Deterministic IEEE-754 big-endian encoding of [value] (4 bytes). Stable byte
 * layout so the folded pool is reproducible; `toRawBits()` preserves NaN bit
 * patterns (no normalization), which is fine for entropy folding.
 */
private fun floatBytes(value: Float): ByteArray {
    val bits = value.toRawBits()
    return byteArrayOf(
        (bits ushr 24).toByte(),
        (bits ushr 16).toByte(),
        (bits ushr 8).toByte(),
        bits.toByte(),
    )
}
