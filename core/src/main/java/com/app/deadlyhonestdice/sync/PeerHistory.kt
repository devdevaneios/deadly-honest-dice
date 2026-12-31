package com.app.deadlyhonestdice.sync

import com.app.deadlyhonestdice.data.HistoryEntry
import com.app.deadlyhonestdice.data.RollHistory
import com.app.deadlyhonestdice.logic.ProvablyFairRNG

/*
 * Peer payload boundary and merged history (HIST-04, SYNC-02, D-02, D-03).
 *
 * The wire format is the locked RollHistory line codec as UTF-8 bytes, "\n"-joined —
 * the same text history_v1 stores. Peer bytes are untrusted and
 * the merged list must never repeat a hashHex.
 */

/** One row of the merged history: a read-side projection built on every read, never stored. */
data class HistoryRow(val entry: HistoryEntry, val fromPeer: Boolean)

/** The Data Layer item limit; a bigger peer payload is dropped whole. */
const val MAX_PEER_PAYLOAD_BYTES = 100 * 1024

/** The own history as wire bytes (same join as [RollHistory.append]). */
fun encodePayload(own: List<HistoryEntry>): ByteArray =
    own.joinToString("\n", transform = RollHistory::encode).toByteArray(Charsets.UTF_8)

/**
 * Decodes an untrusted peer payload. Never throws: oversized input is dropped whole,
 * [RollHistory.decode] drops malformed lines, dedupes by hashHex and keeps the last 100,
 * and every line whose hashHex is not the recomputed roll hash is dropped (Pitfall 3).
 *
 * The hashHex recompute is a boundary integrity filter, not a verdict: the face and
 * serverSeedHash checks stay in verifyRoll on tap (D-04). Only the 7 codec fields are
 * parsed, so no remote verdict can enter.
 */
fun decodePeerPayload(bytes: ByteArray, rng: ProvablyFairRNG = ProvablyFairRNG()): List<HistoryEntry> {
    if (bytes.size > MAX_PEER_PAYLOAD_BYTES) return emptyList()
    return RollHistory.decode(bytes.toString(Charsets.UTF_8)).filter { e ->
        runCatching {
            rng.rollWithHash(e.roll.serverSeed, e.roll.clientSeed, e.roll.nonce).second == e.roll.hashHex
        }.getOrDefault(false)
    }
}

/**
 * Own rows plus peer rows (all nodes in one list), newest first by atMillis (D-02), no
 * truncation (D-03: up to 100 own + 100 per peer). Deduped by hashHex across all sources
 * with own winning, so every row's hashHex is unique as the keyed lists require
 * (Pitfall 4). The stable sort keeps own before peer on equal atMillis.
 */
fun mergeHistory(own: List<HistoryEntry>, peers: List<HistoryEntry>): List<HistoryRow> {
    val ownHashes = own.mapTo(HashSet()) { it.roll.hashHex }
    val ownRows = own.distinctBy { it.roll.hashHex }.map { HistoryRow(it, fromPeer = false) }
    val peerRows = peers.distinctBy { it.roll.hashHex }
        .filter { it.roll.hashHex !in ownHashes }
        .map { HistoryRow(it, fromPeer = true) }
    return (ownRows + peerRows).sortedByDescending { it.entry.atMillis }
}
