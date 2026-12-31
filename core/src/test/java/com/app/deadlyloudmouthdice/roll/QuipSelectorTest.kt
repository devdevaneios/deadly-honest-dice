package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.presentation.roll.selectQuip
import com.app.deadlyloudmouthdice.utils.NumberUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * QUIP-04 failsafe regression gate: [selectQuip] must never throw, and its positive
 * path must reproduce [NumberUtils.quipIndex] byte-for-byte off a real golden
 * vector — not an invented hash (`ProvablyFairRNGTest.kt` golden vector #1).
 */
class QuipSelectorTest {

    // Golden vector #1 (ProvablyFairRNGTest.kt): rollHash whose chars [8,16)
    // (`9e4a3582`) is the SAME slice quipIndex reads — reused verbatim, not invented.
    private val goldenRollHash =
        "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd"

    @Test
    fun selectQuip_picksTheHashPhraseInsideTheFacesOwnGroup() {
        val quips = (1..6).flatMap { face -> (0 until 3).map { "$face-$it" } }
        val index = NumberUtils.quipIndex(goldenRollHash, 3)

        for (face in 1..6) assertEquals("$face-$index", selectQuip(goldenRollHash, face, quips))
    }

    @Test
    fun selectQuip_faceOutOfRange_returnsNullNeverThrows() {
        val quips = (0 until 18).map { "quip-$it" }

        assertNull(selectQuip(goldenRollHash, 0, quips))
        assertNull(selectQuip(goldenRollHash, 7, quips))
    }

    @Test
    fun selectQuip_shortHashHex_returnsNullNeverThrows() {
        val quips = (0 until 18).map { "quip-$it" }

        val result = selectQuip("abc", 1, quips)

        assertNull(result)
    }

    @Test
    fun selectQuip_emptyQuipsList_returnsNullNeverThrows() {
        val result = selectQuip(goldenRollHash, 1, emptyList())

        assertNull(result)
    }
}
