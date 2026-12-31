package com.app.deadlyloudmouthdice.presentation.roll

import com.app.deadlyloudmouthdice.data.Roll
import com.app.deadlyloudmouthdice.logic.ProvablyFairRNG

/**
 * The one verify path for the live ceremony, the phone/watch history and later
 * peer rolls. The overall verdict routes through the single canonical
 * [ProvablyFairRNG.verify] (CORE-04); on failure the two sub-checks are recomputed only
 * so the UI can truthfully show WHICH check failed. The result is never persisted — it
 * is recomputed every time.
 */
fun verifyRoll(roll: Roll, rng: ProvablyFairRNG = ProvablyFairRNG()): VerifyStatus {
    val overall = rng.verify(
        roll.serverSeed, roll.serverSeedHash, roll.clientSeed, roll.nonce, roll.face,
    )
    if (overall) return VerifyStatus.Valid
    // MD-01: a malformed/tampered persisted roll (e.g. corrupted DataStore bytes)
    // makes ProvablyFairRNG.kt's require() guards throw IllegalArgumentException.
    // runCatching keeps that internal fail-fast contract intact (ProvablyFairRNG.kt
    // is not modified) while ensuring verification itself never crashes — it reports
    // both sub-checks failed instead.
    val (hashOk, valueOk) = runCatching {
        val hashOk = rng.serverSeedHash(roll.serverSeed) == roll.serverSeedHash
        val valueOk = rng.rollWithHash(roll.serverSeed, roll.clientSeed, roll.nonce).first == roll.face
        hashOk to valueOk
    }.getOrElse { false to false }
    return VerifyStatus.Invalid(hashOk = hashOk, valueOk = valueOk)
}
