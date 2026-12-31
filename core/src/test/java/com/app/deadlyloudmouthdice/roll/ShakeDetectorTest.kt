package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.presentation.roll.ShakeDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM gate for the shake seam (SENSOR-01 threshold + SENSOR-05 cooldown
 * debounce). Mirrors the zero-framework discipline of NumberUtils / SeedGenTest:
 * ShakeDetector has no Android import, so its magnitude + nanosecond-cooldown
 * logic is provable in the plain `test` source set.
 *
 * Timestamps are elapsed-realtime NANOSECONDS (SensorEvent.timestamp, Assumption
 * A2). The cooldown constant is 1_000_000_000L ns == ~1000 ms.
 */
class ShakeDetectorTest {

    @Test
    fun belowThreshold_doesNotFire() {
        val detector = ShakeDetector()
        // magnitude sqrt(1+1+1) ~= 1.73 m/s², well below the 20 m/s² threshold.
        assertFalse(detector.onSample(1f, 1f, 1f, 0L))
    }

    @Test
    fun armMovementAndExactThreshold_doNotFire() {
        assertFalse(ShakeDetector().onSample(0f, 0f, 15f, 10L))
        assertFalse(ShakeDetector().onSample(0f, 0f, 20f, 10L))
    }

    @Test
    fun aboveThreshold_firesOnce() {
        val detector = ShakeDetector()
        // magnitude 25 m/s² > 20 threshold → fires.
        assertTrue(detector.onSample(0f, 0f, 25f, 10L))
        assertTrue(ShakeDetector().onSample(0f, 0f, 20.5f, 10L))
    }

    @Test
    fun withinCooldown_doesNotFire() {
        val detector = ShakeDetector()
        assertTrue("first strong sample must fire", detector.onSample(0f, 0f, 25f, 10L))
        // 500 ms later (< 1000 ms cooldown): continued shaking must NOT machine-gun rolls.
        assertFalse(
            "sample within cooldown must be suppressed (SENSOR-05)",
            detector.onSample(0f, 0f, 25f, 500_000_000L),
        )
    }

    @Test
    fun afterCooldown_firesAgain() {
        val detector = ShakeDetector()
        assertTrue(detector.onSample(0f, 0f, 25f, 10L))
        assertFalse(detector.onSample(0f, 0f, 25f, 500_000_000L))
        // 1.1 s after the first fire: cooldown elapsed → fires again.
        assertTrue(
            "sample after cooldown must fire again",
            detector.onSample(0f, 0f, 25f, 1_100_000_000L),
        )
    }
}
