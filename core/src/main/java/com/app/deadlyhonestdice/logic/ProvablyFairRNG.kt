package com.app.deadlyhonestdice.logic

import com.app.deadlyhonestdice.utils.HashUtils
import com.app.deadlyhonestdice.utils.NumberUtils

/**
 * Provably-fair d6 roll orchestration + verification (pure Kotlin, zero Android).
 *
 * CORE-04 structural guarantee: [rollWithHash] and [verify] assemble the preimage
 * through the SINGLE private [canonicalPreimage] — there is exactly one place the
 * bytes are built, so commit and verify can never diverge.
 */
class ProvablyFairRNG {

    private companion object {
        /** Load-bearing seed shape: exactly 64 LOWERCASE hex chars (external `sha256sum` recipe depends on it). */
        val HEX64 = Regex("[0-9a-f]{64}")
    }

    /**
     * The one and only preimage path (CORE-04).
     *
     * HISTORICAL BUG GUARD: the commit hash AND every recompute hash the
     * hex STRING, never raw seed bytes — `SHA-256(rawBytes) != SHA-256(hexString)`.
     * Do NOT "optimize" by hashing `serverSeed`'s decoded bytes anywhere.
     *
     * No delimiter. The concatenation is unambiguous ONLY because serverSeed and
     * clientSeed are each exactly 64 lowercase hex chars and the variable-length
     * nonce (decimal ASCII) comes last: `[0,64)=server, [64,128)=client, [128,)=nonce`.
     * The `require` guards enforce that load-bearing 64-hex invariant (inherited
     * contract for Phase 3: motion entropy must hash down to 64 hex).
     */
    private fun canonicalPreimage(serverSeed: String, clientSeed: String, nonce: Int): String {
        require(HEX64.matches(serverSeed)) { "serverSeed must be 64 lowercase hex chars" }
        require(HEX64.matches(clientSeed)) { "clientSeed must be 64 lowercase hex chars" }
        return "$serverSeed$clientSeed$nonce"
    }

    /** Commitment hash shown before the roll: SHA-256 of the hex STRING (CORE-04). */
    fun serverSeedHash(serverSeed: String): String {
        require(HEX64.matches(serverSeed)) { "serverSeed must be 64 lowercase hex chars" }
        return HashUtils.sha256Hex(serverSeed)
    }

    /**
     * Deterministic roll (CORE-01/CORE-05): returns `(face 1..6, rollHashHex)`.
     * The hashHex is exposed so downstream (Phase 4 quip) reuses it without a
     * second SHA-256.
     */
    fun rollWithHash(serverSeed: String, clientSeed: String, nonce: Int): Pair<Int, String> {
        val hashHex = HashUtils.sha256Hex(canonicalPreimage(serverSeed, clientSeed, nonce))
        return NumberUtils.faceFromHash(hashHex) to hashHex
    }

    /** Face-only convenience — delegates to [rollWithHash]. */
    fun roll(serverSeed: String, clientSeed: String, nonce: Int): Int =
        rollWithHash(serverSeed, clientSeed, nonce).first

    /**
     * Verifies a revealed tuple (CORE-04). Both checks flow through the single
     * canonical path: the commitment must match AND the recomputed face must
     * equal [expectedValue]. Rejects a tampered commitment or a wrong value.
     *
     * User-facing entry point: malformed seeds (wrong length, uppercase, non-hex)
     * return `false` — a verification screen fed adversarial input must report
     * "invalid", never crash. The internal roll/commit paths keep `require`
     * fail-fast because they are only ever fed app-generated 64-hex seeds.
     */
    fun verify(
        serverSeed: String,
        expectedServerSeedHash: String,
        clientSeed: String,
        nonce: Int,
        expectedValue: Int
    ): Boolean {
        if (!HEX64.matches(serverSeed) || !HEX64.matches(clientSeed)) return false
        if (serverSeedHash(serverSeed) != expectedServerSeedHash) return false
        return rollWithHash(serverSeed, clientSeed, nonce).first == expectedValue
    }
}
