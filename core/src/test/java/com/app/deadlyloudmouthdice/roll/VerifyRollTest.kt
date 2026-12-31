package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.data.Roll
import com.app.deadlyloudmouthdice.data.RollHistory
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatus
import com.app.deadlyloudmouthdice.presentation.roll.verifyRoll
import org.junit.Assert.assertEquals
import org.junit.Test

/** The single verify path used by the ceremony and by history (HIST-02). */
class VerifyRollTest {

    // Golden vectors copied verbatim from RollViewModelTest.
    private val g1 = Roll(
        serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
        serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
        clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
        nonce = 2,
        face = 1,
        hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
    )
    private val g4 = Roll(
        serverSeed = "e925e0d1710785064595478f7b431b442f52af1c55875a99db0ea9656d0e9cda",
        serverSeedHash = "4256be8001f33394a979b93f7ff6bac294f11941c32c5012f44efe138f70d3c7",
        clientSeed = "16c2885525297d1180848aeac75b8fbddaf5e28db93c81cd95b65cf4fd93f906",
        nonce = 0,
        face = 4,
        hashHex = "b5427ed712f6f245585fd1cf695535c1cbaf72970da27b5a05f77903d08427b2",
    )

    @Test
    fun validTuple_isValid() {
        assertEquals(VerifyStatus.Valid, verifyRoll(g1))
        assertEquals(VerifyStatus.Valid, verifyRoll(g4))
    }

    @Test
    fun tamperedCommitment_isInvalidHashOnly() {
        assertEquals(
            VerifyStatus.Invalid(hashOk = false, valueOk = true),
            verifyRoll(g4.copy(serverSeedHash = "00".repeat(32))),
        )
    }

    @Test
    fun tamperedFace_isInvalidValueOnly() {
        assertEquals(
            VerifyStatus.Invalid(hashOk = true, valueOk = false),
            verifyRoll(g4.copy(face = 3)),
        )
    }

    @Test
    fun nonHexServerSeed_isInvalidBoth_withoutThrowing() {
        assertEquals(
            VerifyStatus.Invalid(hashOk = false, valueOk = false),
            verifyRoll(g4.copy(serverSeed = "not-64-hex")),
        )
    }

    @Test
    fun rollReadBackFromHistory_verifiesValid() {
        val line = RollHistory.encode(HistoryEntry(g1, 1_000L))
        val back = RollHistory.decodeLine(line)!!.roll
        assertEquals(VerifyStatus.Valid, verifyRoll(back))
    }
}
