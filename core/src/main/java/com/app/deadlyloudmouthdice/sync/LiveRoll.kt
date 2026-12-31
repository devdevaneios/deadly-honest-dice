package com.app.deadlyloudmouthdice.sync

import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatus
import com.app.deadlyloudmouthdice.presentation.roll.verifyRoll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/* Live mirroring of one roll (SYNC-01, SYNC-03): when to send, what an arrival does to the card. */

/** The roller's own tumble (800 ms) and reveal (700 ms) end before the partner sees the face. */
// shortcut: ignores the animator duration scale, read it here if slow animations must not leak the face.
const val LIVE_SEND_DELAY_MS = 1_500L

/** Content taps that roll are ignored this long after the card moves them. */
const val CARD_TAP_GUARD_MS = 500L

/**
 * Each new newest own roll. The first emission is the stored history and is never emitted,
 * or every app open would put a card on the partner.
 */
fun Flow<List<HistoryEntry>>.newOwnRolls(): Flow<HistoryEntry> = flow {
    var primed = false // separate from last: an empty history has no last hash
    var last: String? = null
    collect { own ->
        val newest = own.lastOrNull() // stored oldest first
        val hash = newest?.roll?.hashHex
        if (primed && newest != null && hash != last) emit(newest)
        primed = true
        last = hash
    }
}

/** One child per roll: neither the delay nor a hanging send holds back the next one. */
suspend fun Flow<List<HistoryEntry>>.mirrorNewRolls(send: suspend (HistoryEntry) -> Unit) = coroutineScope {
    newOwnRolls().collect { entry ->
        launch {
            delay(LIVE_SEND_DELAY_MS)
            send(entry)
        }
    }
}

/** A partner roll with the verdict computed here. */
data class PeerCard(val entry: HistoryEntry, val verify: VerifyStatus)

/** Anything but exactly one valid line, or the roll already shown, keeps [current]. */
fun peerCardFrom(current: PeerCard?, bytes: ByteArray): PeerCard? {
    val entry = decodePeerPayload(bytes).singleOrNull() ?: return current
    if (entry.roll.hashHex == current?.entry?.roll?.hashHex) return current
    return PeerCard(entry, verifyRoll(entry.roll))
}

/** While the local screen is busy a new card waits; a cleared card goes at once. */
fun <T> heldCard(shown: T?, latest: T?, busy: Boolean): T? = if (busy && latest != null) shown else latest
