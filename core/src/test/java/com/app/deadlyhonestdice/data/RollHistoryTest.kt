package com.app.deadlyhonestdice.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-13 line codec: locked field order, strict validation, hashHex identity, cap 100 FIFO. */
class RollHistoryTest {

    // Golden vector #1 (nonce 2, face 1) — vector #4 has nonce 0 and is dropped (Pitfall 2).
    private val g1 = Roll(
        serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
        serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
        clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
        nonce = 2,
        face = 1,
        hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
    )
    private val g1Line =
        "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89," +
            "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75," +
            "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402," +
            "2,1," +
            "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd," +
            "1000"

    /** Distinct entry i: vector #1 with a unique hashHex. */
    private fun entry(i: Int, at: Long = i.toLong()) =
        HistoryEntry(g1.copy(hashHex = "%064x".format(i)), at)

    @Test
    fun encode_vector1_isLockedFieldOrder() {
        assertEquals(g1Line, RollHistory.encode(HistoryEntry(g1, 1000L)))
    }

    @Test
    fun decodeLine_roundTripsEncode() {
        val e = HistoryEntry(g1, 1000L)
        assertEquals(e, RollHistory.decodeLine(RollHistory.encode(e)))
    }

    @Test
    fun decodeLine_rejectsEveryMalformedShape() {
        val f = g1Line.split(',')
        fun with(i: Int, v: String) = f.toMutableList().also { it[i] = v }.joinToString(",")
        val g4Line = "e925e0d1710785064595478f7b431b442f52af1c55875a99db0ea9656d0e9cda," +
            "4256be8001f33394a979b93f7ff6bac294f11941c32c5012f44efe138f70d3c7," +
            "16c2885525297d1180848aeac75b8fbddaf5e28db93c81cd95b65cf4fd93f906," +
            "0,4,b5427ed712f6f245585fd1cf695535c1cbaf72970da27b5a05f77903d08427b2,1000"
        val bad = listOf(
            f.take(6).joinToString(","),              // 6 fields
            "$g1Line,1",                               // 8 fields
            with(0, f[0].uppercase()),                 // uppercase hex
            with(1, f[1].drop(1)),                     // 63-char hex
            with(5, f[5].drop(1)),                     // 63-char hashHex
            with(4, "0"),                              // face 0
            with(4, "7"),                              // face 7
            g4Line,                                    // nonce 0 (vector #4)
            with(3, "-2"),                             // negative nonce
            with(3, "two"),                            // non-numeric nonce
            with(6, "-1"),                             // negative atMillis
            with(6, "soon"),                           // non-numeric atMillis
        )
        bad.forEach { assertNull("must reject: $it", RollHistory.decodeLine(it)) }
    }

    @Test
    fun decode_nullOrEmpty_isEmpty() {
        assertTrue(RollHistory.decode(null).isEmpty())
        assertTrue(RollHistory.decode("").isEmpty())
    }

    @Test
    fun decode_keepsValidLinesAroundGarbage() {
        val a = entry(1)
        val b = entry(2)
        val raw = listOf(RollHistory.encode(a), "garbage,line", RollHistory.encode(b)).joinToString("\n")
        assertEquals(listOf(a, b), RollHistory.decode(raw))
    }

    @Test
    fun decode_duplicateHashHex_keptOnce() {
        val line = RollHistory.encode(HistoryEntry(g1, 1000L))
        assertEquals(listOf(HistoryEntry(g1, 1000L)), RollHistory.decode("$line\n$line"))
    }

    @Test
    fun append_101st_evictsOldest_newestLast() {
        var raw: String? = null
        for (i in 1..101) raw = RollHistory.append(raw, entry(i))
        val list = RollHistory.decode(raw)
        assertEquals(RollHistory.MAX_ENTRIES, list.size)
        assertEquals(entry(2), list.first())
        assertEquals(entry(101), list.last())
    }

    @Test
    fun append_equalAtMillis_bothKept_inInsertionOrder() {
        val later = entry(2, at = 5L)
        val earlier = entry(1, at = 5L)
        val raw = RollHistory.append(RollHistory.append(null, later), earlier)
        assertEquals(listOf(later, earlier), RollHistory.decode(raw))
    }

    @Test
    fun decode_150Lines_returnsLast100() {
        val all = (1..150).map { entry(it) }
        val list = RollHistory.decode(all.joinToString("\n", transform = RollHistory::encode))
        assertEquals(all.takeLast(100), list)
    }
}
