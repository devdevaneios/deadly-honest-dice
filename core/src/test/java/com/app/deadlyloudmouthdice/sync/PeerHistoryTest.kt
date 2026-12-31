package com.app.deadlyloudmouthdice.sync

import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.data.Roll
import com.app.deadlyloudmouthdice.data.RollHistory
import com.app.deadlyloudmouthdice.logic.ProvablyFairRNG
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatus
import com.app.deadlyloudmouthdice.presentation.roll.verifyRoll
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-02 / HIST-04: the untrusted peer boundary and the merged, origin-labelled history. */
class PeerHistoryTest {

    // Golden vector #1 (nonce 2, face 1) — vector #4 has nonce 0 and is dropped.
    private val g1 = Roll(
        serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
        serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
        clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
        nonce = 2,
        face = 1,
        hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
    )

    /** Distinct entry i: vector #1 with a unique hashHex. */
    private fun entry(i: Int, at: Long = i.toLong()) =
        HistoryEntry(g1.copy(hashHex = "%064x".format(i)), at)

    private val rng = ProvablyFairRNG()

    /** A REAL tuple: g1's seeds with nonce [n], face and hashHex recomputed. */
    private fun real(n: Int, at: Long = n.toLong()): HistoryEntry {
        val (face, hashHex) = rng.rollWithHash(g1.serverSeed, g1.clientSeed, n)
        return HistoryEntry(g1.copy(nonce = n, face = face, hashHex = hashHex), at)
    }

    private fun bytesOf(vararg lines: String) = lines.joinToString("\n").toByteArray(Charsets.UTF_8)

    private fun assertUniqueHashes(rows: List<HistoryRow>) {
        val hashes = rows.map { it.entry.roll.hashHex }
        assertEquals("duplicate hashHex in merged list", hashes.size, hashes.toSet().size)
    }

    // --- encodePayload ---

    @Test
    fun encodePayload_single_isUtf8OfCodecLine() {
        val e = HistoryEntry(g1, 1000L)
        assertArrayEquals(RollHistory.encode(e).toByteArray(Charsets.UTF_8), encodePayload(listOf(e)))
    }

    @Test
    fun encodePayload_empty_isEmptyArray() {
        assertEquals(0, encodePayload(emptyList()).size)
    }

    @Test
    fun encodePayload_100MaxLengthEntries_fitsDataItemLimit() {
        val max = (1..100).map { i ->
            HistoryEntry(entry(i).roll.copy(nonce = Int.MAX_VALUE), Long.MAX_VALUE)
        }
        val size = encodePayload(max).size
        assertTrue("payload $size B exceeds ${MAX_PEER_PAYLOAD_BYTES} B", size <= 100 * 1024)
        assertEquals(100 * 1024, MAX_PEER_PAYLOAD_BYTES)
    }

    // --- decodePeerPayload ---

    @Test
    fun roundTrip_g1_decodesAndVerifiesValid() {
        val e = HistoryEntry(g1, 1000L)
        val back = decodePeerPayload(encodePayload(listOf(e)))
        assertEquals(listOf(e), back)
        assertEquals(VerifyStatus.Valid, verifyRoll(back.single().roll))
    }

    @Test
    fun forgedHashHex_isDropped_realLineKept() {
        val forged = entry(9, at = 500L)
        val good = HistoryEntry(g1, 1000L)
        assertEquals(listOf(good), decodePeerPayload(encodePayload(listOf(forged, good))))
    }

    @Test
    fun tamperedFace_survivesDecode_butVerifiesInvalidValue() {
        val tampered = HistoryEntry(g1.copy(face = 2), 1000L)
        val back = decodePeerPayload(encodePayload(listOf(tampered)))
        assertEquals(listOf(tampered), back)
        assertEquals(VerifyStatus.Invalid(hashOk = true, valueOk = false), verifyRoll(back.single().roll))
    }

    @Test
    fun tamperedServerSeedHash_survivesDecode_butVerifiesInvalidHash() {
        val tampered = HistoryEntry(g1.copy(serverSeedHash = "00".repeat(32)), 1000L)
        val back = decodePeerPayload(encodePayload(listOf(tampered)))
        assertEquals(listOf(tampered), back)
        val v = verifyRoll(back.single().roll)
        assertTrue("must be Invalid with hashOk=false: $v", v is VerifyStatus.Invalid && !v.hashOk)
    }

    @Test
    fun emptyAndGarbage_areEmpty_withoutThrowing() {
        assertTrue(decodePeerPayload(ByteArray(0)).isEmpty())
        assertTrue(decodePeerPayload("a,b,c".toByteArray(Charsets.UTF_8)).isEmpty())
    }

    @Test
    fun invalidUtf8_isEmpty_withoutThrowing() {
        assertTrue(decodePeerPayload(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00)).isEmpty())
    }

    @Test
    fun oversizedPayload_isEmpty_evenWithValidFirstLine() {
        val head = encodePayload(listOf(HistoryEntry(g1, 1000L))) + "\n".toByteArray(Charsets.UTF_8)
        val bytes = head + ByteArray(MAX_PEER_PAYLOAD_BYTES + 1 - head.size) { 'x'.code.toByte() }
        assertEquals(MAX_PEER_PAYLOAD_BYTES + 1, bytes.size)
        assertTrue(decodePeerPayload(bytes).isEmpty())
    }

    @Test
    fun exactlyMaxBytes_isStillDecoded() {
        val head = encodePayload(listOf(HistoryEntry(g1, 1000L))) + "\n".toByteArray(Charsets.UTF_8)
        val bytes = head + ByteArray(MAX_PEER_PAYLOAD_BYTES - head.size) { 'x'.code.toByte() }
        assertEquals(listOf(HistoryEntry(g1, 1000L)), decodePeerPayload(bytes))
    }

    @Test
    fun realTuples150_decodeToLast100() {
        val all = (1..150).map { real(it) }
        val back = decodePeerPayload(encodePayload(all))
        assertEquals(all.takeLast(100), back)
        assertTrue(back.all { verifyRoll(it.roll) == VerifyStatus.Valid })
    }

    @Test
    fun forgedLineEqualToOwnHash_isDropped_ownRowStaysOwn() {
        val own = HistoryEntry(g1, 1000L)
        // Real seeds of nonce 3, but hashHex claims to be the user's own g1 row.
        val forged = real(3, at = 2000L).let { it.copy(roll = it.roll.copy(hashHex = g1.hashHex)) }
        val peers = decodePeerPayload(bytesOf(RollHistory.encode(forged)))
        assertTrue(peers.isEmpty())
        assertEquals(listOf(HistoryRow(own, fromPeer = false)), mergeHistory(listOf(own), peers))
    }

    // --- mergeHistory ---

    @Test
    fun merge_ownAndPeerShareHash_oneOwnRow() {
        val own = entry(1, at = 10)
        val peerCopy = entry(1, at = 99)
        assertEquals(listOf(HistoryRow(own, fromPeer = false)), mergeHistory(listOf(own), listOf(peerCopy)))
    }

    @Test
    fun merge_twoPeerNodesRepeatingHash_oneRow() {
        val nodeA = listOf(entry(5, at = 50))
        val nodeB = listOf(entry(5, at = 51), entry(6, at = 60))
        val rows = mergeHistory(emptyList(), nodeA + nodeB)
        assertEquals(2, rows.size)
        assertUniqueHashes(rows)
        assertTrue(rows.all { it.fromPeer })
    }

    @Test
    fun merge_sortsNewestFirst_ownFirstOnTie() {
        val own = listOf(entry(1, at = 10), entry(2, at = 30))
        val peers = listOf(entry(3, at = 20), entry(4, at = 30))
        val rows = mergeHistory(own, peers)
        assertEquals(
            listOf(
                HistoryRow(entry(2, at = 30), false),
                HistoryRow(entry(4, at = 30), true),
                HistoryRow(entry(3, at = 20), true),
                HistoryRow(entry(1, at = 10), false),
            ),
            rows,
        )
    }

    @Test
    fun merge_100Own_100Peer_gives200Rows_allUnique() {
        val own = (1..100).map { entry(it) }
        val peers = (101..200).map { entry(it) }
        val rows = mergeHistory(own, peers)
        assertEquals(200, rows.size)
        assertUniqueHashes(rows)
        assertEquals(100, rows.count { it.fromPeer })
    }

    @Test
    fun merge_everyPeerRowFromDecode_passedLocalRecompute() {
        val own = listOf(real(1))
        val peers = decodePeerPayload(encodePayload(listOf(real(1, at = 7), real(2), entry(77))))
        val rows = mergeHistory(own, peers)
        assertUniqueHashes(rows)
        assertEquals(listOf(HistoryRow(real(2), true), HistoryRow(real(1), false)), rows)
        rows.filter { it.fromPeer }.forEach { r ->
            with(r.entry.roll) { assertEquals(hashHex, rng.rollWithHash(serverSeed, clientSeed, nonce).second) }
        }
    }
}
