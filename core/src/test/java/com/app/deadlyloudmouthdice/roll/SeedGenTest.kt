package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.logic.ProvablyFairRNG
import com.app.deadlyloudmouthdice.presentation.roll.SecureRandomClientSeedProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fuzz gate for the SecureRandom → 64-lowercase-hex seed generator (CORE-02).
 *
 * Proves the seam output always satisfies the exact shape `ProvablyFairRNG`
 * enforces (`HEX64 = Regex("[0-9a-f]{64}")`), so a generated clientSeed can
 * never crash the roll on the length/case `require` guard, and that seeds do not
 * repeat (no weak/fixed seeding).
 */
class SeedGenTest {

    private val hex64 = Regex("[0-9a-f]{64}")

    @Test
    fun sample_isAlways64LowercaseHex_overManySamples() {
        val provider = SecureRandomClientSeedProvider()
        val seen = HashSet<String>()
        repeat(1000) { i ->
            val seed = provider.sample()
            assertTrue(
                "sample #$i must be exactly 64 lowercase hex chars, was: $seed",
                hex64.matches(seed),
            )
            seen += seed
        }
        // Over 1000 256-bit samples, a collision is astronomically improbable.
        assertEquals("1000 samples must all be distinct", 1000, seen.size)
    }

    @Test
    fun sample_isAcceptedBy_provablyFairRNG_hexGuard() {
        val rng = ProvablyFairRNG()
        val seed = SecureRandomClientSeedProvider().sample()
        // Must not throw — proves the seam output satisfies the HEX64 require guard.
        val hash = rng.serverSeedHash(seed)
        assertTrue("serverSeedHash output must itself be 64 lowercase hex", hex64.matches(hash))
    }

    @Test
    fun sample_twoConsecutiveCalls_differ() {
        val provider = SecureRandomClientSeedProvider()
        assertNotEquals(provider.sample(), provider.sample())
    }
}
