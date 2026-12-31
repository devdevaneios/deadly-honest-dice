package com.app.deadlyhonestdice.presentation.roll

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The clientSeed entropy seam (pure Kotlin — zero Android /
 * Compose imports).
 *
 * Contract: [sample] returns exactly 64 LOWERCASE hex chars (`[0-9a-f]{64}`) —
 * the shape `ProvablyFairRNG` requires. This is the load-bearing Phase-3 seam:
 * Phase 3 will supply a `MotionClientSeedProvider` that hashes
 * `SecureRandom‖accelerometer` bytes down to 64 hex, swapping the
 * implementation with NO change to the ViewModel API.
 */
fun interface ClientSeedProvider {
    /** @return exactly 64 lowercase hex characters (256 bits of entropy). */
    fun sample(): String
}

/**
 * Fills a 32-byte array (256 bits = 64 hex chars, CORE-02) from this
 * [SecureRandom] and lowercase-hex-encodes it.
 *
 * Uses Kotlin 2.2 `ByteArray.toHexString()` (lowercase by default, no sign
 * extension). NEVER widen a byte to Int before formatting — that sign-extends
 * negative bytes to `ffffffxx`, producing >64 chars that fail
 * `ProvablyFairRNG`'s `HEX64` guard. Also used by 02-02's
 * ViewModel to generate the rotating serverSeed.
 */
@OptIn(ExperimentalStdlibApi::class)
fun SecureRandom.nextHex32(): String {
    val bytes = ByteArray(32)
    nextBytes(bytes)
    return bytes.toHexString()
}

/**
 * Phase-2 [ClientSeedProvider]: `SecureRandom` only.
 *
 * Reuses a single [SecureRandom] instance and NEVER re-seeds it — a caller-fixed
 * seed would make the output predictable. The default
 * constructor arg lets tests inject a fresh instance if needed without ever
 * fixing the seed.
 */
class SecureRandomClientSeedProvider(
    private val rng: SecureRandom = SecureRandom(),
) : ClientSeedProvider {
    override fun sample(): String = rng.nextHex32()
}

/**
 * Phase-3 load-bearing [ClientSeedProvider]: the clientSeed is
 * `SHA-256(SecureRandom floor 32B ‖ motionPool 32B)` — the mandatory
 * mix(SecureRandom, pool), NOT H(motion). Swaps in for
 * [SecureRandomClientSeedProvider] at construction with NO change to the
 * ViewModel API.
 *
 * Both byte sources are injected as `() -> ByteArray` lambdas. This keeps the
 * golden vector deterministic for FIXED inputs WITHOUT ever fixing a
 * `SecureRandom` seed (re-seeding would make the floor predictable — the seam's
 * standing prohibition). In production [secureRandomBytes] draws 32 fresh
 * `SecureRandom` bytes and [poolSnapshot] returns a frozen copy of the
 * accelerometer entropy pool.
 *
 * Preimage ORDER is load-bearing: floor is fed FIRST, then the pool. Reordering
 * changes the digest and breaks the reproducible vector.
 *
 * SENSOR-04: because the 32-byte `SecureRandom` floor is mixed in
 * unconditionally, a stationary wrist (near-zero / constant pool) still produces
 * a full 256-bit clientSeed.
 */
class MotionClientSeedProvider(
    private val secureRandomBytes: () -> ByteArray,
    private val poolSnapshot: () -> ByteArray,
) : ClientSeedProvider {
    /**
     * @return exactly 64 lowercase hex chars — `SHA-256(floor ‖ pool)`.
     *
     * A FRESH [MessageDigest] per call (never a shared/long-lived instance):
     * a sensor-callback thread and the roll thread may hash concurrently and
     * [MessageDigest] is not thread-safe. The shared-pool
     * lock is Wave 2's concern; this mix stays trivially correct.
     */
    @OptIn(ExperimentalStdlibApi::class)
    override fun sample(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(secureRandomBytes()) // floor FIRST (order is load-bearing)
        digest.update(poolSnapshot())
        // ByteArray.toHexString(): lowercase, no sign extension. NEVER widen a
        // byte to Int before encoding.
        return digest.digest().toHexString()
    }
}
