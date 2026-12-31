package com.app.deadlyhonestdice.roll

import com.app.deadlyhonestdice.presentation.roll.selectQuip
import com.app.deadlyhonestdice.utils.NumberUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * QUIP-04 failsafe regression gate: [selectQuip] must never throw, and its positive
 * path must reproduce [NumberUtils.quipIndex] byte-for-byte off a real Phase 1 golden
 * vector — not an invented hash (`ProvablyFairRNGTest.kt` golden vector #1).
 */
class QuipSelectorTest {

    // Phase 1 golden vector #1 (ProvablyFairRNGTest.kt): rollHash whose chars [8,16)
    // (`9e4a3582`) is the SAME slice quipIndex reads — reused verbatim, not invented.
    private val goldenRollHash =
        "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd"

    @Test
    fun selectQuip_deterministicMatch_reproducesQuipIndex() {
        val quips = (0 until 12).map { "quip-$it" }
        val expectedIndex = NumberUtils.quipIndex(goldenRollHash, quips.size)

        val result = selectQuip(goldenRollHash, quips)

        assertEquals(quips[expectedIndex], result)
    }

    @Test
    fun selectQuip_shortHashHex_returnsNullNeverThrows() {
        val quips = listOf("a", "b", "c")

        val result = selectQuip("abc", quips)

        assertNull(result)
    }

    @Test
    fun selectQuip_emptyQuipsList_returnsNullNeverThrows() {
        val result = selectQuip(goldenRollHash, emptyList())

        assertNull(result)
    }
}
