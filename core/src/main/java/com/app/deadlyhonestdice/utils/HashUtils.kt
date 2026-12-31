package com.app.deadlyhonestdice.utils

import java.security.MessageDigest

/**
 * Stateless SHA-256 hashing — the sole SHA-256 entry point for the app.
 *
 * A FRESH [MessageDigest] is obtained inside [sha256Hex] on every call. Do NOT
 * hoist it to a cached object/class field: [MessageDigest] is stateful and NOT
 * thread-safe (research Pitfall 1). In Phase 3 a sensor-callback thread and the
 * roll thread may hash concurrently; a shared instance would interleave and
 * produce corrupt, non-reproducible hashes. A fresh instance per call is
 * sub-microsecond and trivially correct.
 */
object HashUtils {
    /**
     * @return lowercase 64-char hex SHA-256 of the UTF-8 bytes of [input].
     *
     * `"%02x".format(it)` on a [Byte] already yields the correct unsigned,
     * zero-padded, lowercase hex — do NOT `.toInt()` first (sign-extends
     * negative bytes to `ffffffff…` and silently corrupts every hash).
     */
    fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
