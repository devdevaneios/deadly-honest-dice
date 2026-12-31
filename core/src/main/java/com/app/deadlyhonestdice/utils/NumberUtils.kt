package com.app.deadlyhonestdice.utils

/**
 * Deterministic integer math over a hex hash (zero framework, JVM-unit-testable).
 */
object NumberUtils {
    /**
     * Maps a roll hash to a d6 face 1..6 from the FIRST 8 hex chars (32 bits).
     *
     * DOCUMENTED MODULO, not rejection sampling (locked decision). At 32-bit
     * width over 6 faces the distribution is very slightly biased:
     *   - faces 1–4 over-represented by +4.7e-10
     *   - faces 5–6 under-represented by −9.3e-10  (worst-case magnitude 9.3e-10)
     * This is statistically undetectable and fully deterministic.
     * Do NOT narrow the 32-bit slice or add a d20 without switching to
     * rejection sampling (the bias grows as the slice narrows / faces increase).
     *
     * MUST use `toLong(16)`: 8 hex can exceed Int.MAX (e.g. `e5a439fc` =
     * 3_852_745_212 > 2^31−1) → `toInt(16)` would throw NumberFormatException.
     */
    fun faceFromHash(hashHex: String): Int {
        require(hashHex.length >= 8) { "hashHex must be at least 8 chars" }
        return ((hashHex.substring(0, 8).toLong(16) % 6) + 1).toInt()
    }

    /**
     * Contract-lock for the Phase 4 humour quip (QUIP-02): reuses chars [8,16)
     * of the SAME rollHash — no second SHA-256. Documented/locked here; the quip
     * selection UI/strings are NOT part of Phase 1.
     */
    fun quipIndex(hashHex: String, total: Int): Int {
        require(total > 0) { "total must be positive" }
        require(hashHex.length >= 16) { "hashHex must be at least 16 chars" }
        return (hashHex.substring(8, 16).toLong(16) % total).toInt()
    }
}
