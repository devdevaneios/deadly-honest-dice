package com.app.deadlyloudmouthdice

import com.app.deadlyloudmouthdice.utils.HashUtils
import com.app.deadlyloudmouthdice.utils.NumberUtils
import com.app.deadlyloudmouthdice.utils.VerifyExample
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression lock for the Help screen's worked example (VERIFY-03).
 *
 * Mechanically re-derives every value HelpScreen.kt will display from
 * [VerifyExample]'s stored serverSeed/clientSeed/nonce via the SAME
 * HashUtils/NumberUtils functions the production roll path uses. A future
 * edit to VerifyExample.kt that breaks byte-exactness fails the build
 * instead of silently drifting from the code it claims to describe.
 */
class HelpContentTest {

    @Test
    fun serverSeedHash_matchesActualHashUtilsOutput() {
        assertEquals(
            VerifyExample.SERVER_SEED_HASH,
            HashUtils.sha256Hex(VerifyExample.SERVER_SEED),
        )
    }

    @Test
    fun rollHash_matchesActualHashUtilsOutput() {
        // Canonical preimage: serverSeed + clientSeed + nonce (decimal ASCII), no
        // delimiter — the SAME order ProvablyFairRNG.canonicalPreimage uses.
        val preimage = "${VerifyExample.SERVER_SEED}${VerifyExample.CLIENT_SEED}${VerifyExample.NONCE}"
        assertEquals(
            VerifyExample.ROLL_HASH,
            HashUtils.sha256Hex(preimage),
        )
    }

    @Test
    fun face_matchesActualNumberUtilsOutput() {
        assertEquals(
            VerifyExample.FACE,
            NumberUtils.faceFromHash(VerifyExample.ROLL_HASH),
        )
    }
}
