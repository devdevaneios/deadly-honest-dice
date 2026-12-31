package com.app.deadlyloudmouthdice.presentation.roll

import com.app.deadlyloudmouthdice.utils.NumberUtils

/**
 * The ENTIRE QUIP-04 failsafe surface (RollViewModel's "compute status, never throw
 * uncaught" idiom, mirrored here): a pure, non-Composable lookup reusing
 * [NumberUtils.quipIndex] verbatim (golden-vector-locked, QUIP-02 contract-lock —
 * never reimplemented). A malformed/short [hashHex] or an empty [quips] list trips
 * `quipIndex`'s internal `require`s, caught here and returned as `null` instead of
 * propagating out of the reveal path. This is the ONLY place that
 * performs the quip lookup — the caller computes this ONCE and passes the resolved
 * string down to both [QuipBubble] and the merged `contentDescription` (no duplicate
 * lookup).
 *
 * [quips] holds the same number of phrases for each face, faces 1 to 6 in order.
 */
fun selectQuip(hashHex: String, face: Int, quips: List<String>): String? = runCatching {
    val perFace = quips.size / 6
    quips[(face - 1) * perFace + NumberUtils.quipIndex(hashHex, perFace)]
}.getOrNull()
