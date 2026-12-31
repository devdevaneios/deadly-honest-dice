package com.app.deadlyloudmouthdice.utils

/**
 * The Help screen's (VERIFY-03) worked example — golden vector #1, copied
 * VERBATIM from `ProvablyFairRNGTest.kt` so the on-screen recipe is provably
 * the SAME bytes `ProvablyFairRNG`/[HashUtils] would produce, never a
 * hand-typed, independently-derived example.
 *
 * These are raw hex/crypto values, NOT localizable content — they
 * intentionally do NOT live in `strings.xml`. Only the recipe's surrounding
 * LABELS (built in `HelpScreen.kt`) are localized strings. This object is
 * the SINGLE SOURCE the Help screen renders from, so a future edit to any
 * value here is caught by `HelpContentTest` instead of silently drifting
 * from the code it claims to describe.
 */
object VerifyExample {
    const val SERVER_SEED = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89"
    const val CLIENT_SEED = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402"
    const val NONCE = 2
    const val SERVER_SEED_HASH = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75"
    const val ROLL_HASH = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd"
    const val FACE = 1
}
