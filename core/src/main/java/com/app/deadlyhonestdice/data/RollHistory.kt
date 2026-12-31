package com.app.deadlyhonestdice.data

/** One persisted history row: a revealed [roll] and the wall-clock time it was saved. */
data class HistoryEntry(val roll: Roll, val atMillis: Long)

/**
 * Line codec for the capped local roll history (D-13).
 *
 * One entry per line, fields joined by single commas in the LOCKED order
 * `serverSeed,serverSeedHash,clientSeed,nonce,face,hashHex,atMillis`. This order is
 * both the on-disk format and the Phase 8 wire format — changing it needs a new key.
 *
 * Only revealed tuples are ever passed in: the store appends inside `saveLastRoll`,
 * which runs after the roll is computed, so an unrevealed commitment seed is never
 * written. Stored oldest-first in insertion order (never sorted by time); the UI
 * reverses for newest-first. Persisted text is untrusted on read: malformed or
 * duplicate lines are dropped, so the next [append] rewrites the store without them.
 */
object RollHistory {
    const val MAX_ENTRIES = 100

    // Same shape as ProvablyFairRNG's private guard (that file stays locked).
    private val HEX64 = Regex("[0-9a-f]{64}")

    fun encode(e: HistoryEntry): String = with(e.roll) {
        "$serverSeed,$serverSeedHash,$clientSeed,$nonce,$face,$hashHex,${e.atMillis}"
    }

    fun decodeLine(line: String): HistoryEntry? {
        val f = line.split(',')
        if (f.size != 7) return null
        if (!HEX64.matches(f[0]) || !HEX64.matches(f[1]) || !HEX64.matches(f[2]) || !HEX64.matches(f[5])) return null
        val nonce = f[3].toIntOrNull()?.takeIf { it > 0 } ?: return null
        val face = f[4].toIntOrNull()?.takeIf { it in 1..6 } ?: return null
        val at = f[6].toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return HistoryEntry(Roll(f[0], f[1], f[2], nonce, face, f[5]), at)
    }

    /** Oldest-first; malformed lines dropped, first occurrence per hashHex kept, capped. */
    fun decode(raw: String?): List<HistoryEntry> =
        raw.orEmpty().lineSequence()
            .mapNotNull(::decodeLine)
            .distinctBy { it.roll.hashHex }
            .toList()
            .takeLast(MAX_ENTRIES)

    fun append(raw: String?, e: HistoryEntry): String =
        (decode(raw) + e).takeLast(MAX_ENTRIES).joinToString("\n", transform = ::encode)
}
