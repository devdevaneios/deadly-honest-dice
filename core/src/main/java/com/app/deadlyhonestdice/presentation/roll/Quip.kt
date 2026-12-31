package com.app.deadlyhonestdice.presentation.roll

import com.app.deadlyhonestdice.utils.NumberUtils

/**
 * The ENTIRE QUIP-04 failsafe surface (RollViewModel's "compute status, never throw
 * uncaught" idiom, mirrored here): a pure, non-Composable lookup reusing
 * [NumberUtils.quipIndex] verbatim (Phase 1 golden-vector-locked, QUIP-02 contract-lock —
 * never reimplemented). A malformed/short [hashHex] or an empty [quips] list trips
 * `quipIndex`'s internal `require`s, caught here and returned as `null` instead of
 * propagating out of the reveal path. This is the ONLY place in this phase's code that
 * performs the quip lookup — the caller computes this ONCE and passes the resolved
 * string down to both [QuipBubble] and the merged `contentDescription` (no duplicate
 * lookup).
 */
fun selectQuip(hashHex: String, quips: List<String>): String? =
    runCatching { quips[NumberUtils.quipIndex(hashHex, quips.size)] }.getOrNull()
