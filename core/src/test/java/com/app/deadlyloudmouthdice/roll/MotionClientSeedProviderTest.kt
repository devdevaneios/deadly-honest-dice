package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.presentation.roll.MotionClientSeedProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden-vector gate for the load-bearing motion mix (SENSOR-03 determinism +
 * SENSOR-04 constant-pool full entropy).
 *
 * The frozen clientSeed the app reveals is `SHA-256(SecureRandom floor 32B ‖
 * motionPool 32B)`. This test freezes both byte sources via lambdas (NEVER by
 * seeding SecureRandom — the ClientSeedProvider seam forbids re-seeding) and
 * pins the digest to a value reproduced OUT-OF-BAND:
 *
 *   printf '\x11'×32 '\x22'×32 | sha256sum
 *     → 5189c77d29fe5d546a045ec46986852785fea5c13ac7da9c115ff5fb6edf817c
 *
 * A match proves frozen == revealed for fixed inputs, and pins the preimage
 * ORDER (floor THEN pool) — reordering breaks the vector.
 */
class MotionClientSeedProviderTest {

    private val hex64 = Regex("[0-9a-f]{64}")

    private val expected =
        "5189c77d29fe5d546a045ec46986852785fea5c13ac7da9c115ff5fb6edf817c"

    @Test
    fun sample_matchesReproducibleGoldenVector() {
        val floor = ByteArray(32) { 0x11.toByte() }
        val pool = ByteArray(32) { 0x22.toByte() }
        val provider = MotionClientSeedProvider(
            secureRandomBytes = { floor },
            poolSnapshot = { pool },
        )

        val seed = provider.sample()

        assertEquals("clientSeed must be exactly 64 hex chars", 64, seed.length)
        assertTrue("clientSeed must be 64 lowercase hex", hex64.matches(seed))
        assertEquals("SHA-256(floor ‖ pool) must match the golden vector", expected, seed)
    }

    @Test
    fun sample_constantPool_stillFullEntropyHex() {
        // SENSOR-04: a stationary wrist yields a constant/all-zero motion pool;
        // the SecureRandom floor still delivers a full 256-bit seed.
        val floor = ByteArray(32) { 0x11.toByte() }
        val emptyPool = ByteArray(32) // all zeros
        val provider = MotionClientSeedProvider(
            secureRandomBytes = { floor },
            poolSnapshot = { emptyPool },
        )

        val seed = provider.sample()

        assertEquals(64, seed.length)
        assertTrue("constant pool must still yield 64 lowercase hex", hex64.matches(seed))
    }
}
