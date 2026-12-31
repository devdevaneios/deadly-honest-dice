package com.app.deadlyhonestdice.data

/**
 * The persisted last-completed-roll tuple (pure Kotlin, zero Android).
 *
 * LOAD-BEARING INVARIANT: [serverSeed], [clientSeed], and [hashHex] are each
 * exactly 64 LOWERCASE hex chars (`[0-9a-f]{64}`) — the same shape
 * `ProvablyFairRNG` enforces via its `require(HEX64.matches(...))` guards. A
 * value that violates this shape will make `rollWithHash`/`serverSeedHash`
 * throw. [serverSeedHash] is the SHA-256 (also 64 lowercase hex) of the hex
 * STRING of [serverSeed] (CORE-04).
 *
 * This is the durable reveal/verify tuple: it round-trips through DataStore so
 * the ceremony screen can redisplay the last roll after an app restart. The
 * 02-02 `RollState.Revealed` imports this exact type.
 */
data class Roll(
    val serverSeed: String,
    val serverSeedHash: String,
    val clientSeed: String,
    val nonce: Int,
    val face: Int,
    val hashHex: String,
)
