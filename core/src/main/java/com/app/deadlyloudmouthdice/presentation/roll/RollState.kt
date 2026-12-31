package com.app.deadlyloudmouthdice.presentation.roll

import com.app.deadlyloudmouthdice.data.Roll

/**
 * Result of the local verify recomputation (VERIFY-01).
 *
 * The overall verdict always routes through [com.app.deadlyloudmouthdice.logic.ProvablyFairRNG.verify]
 * (CORE-04 single path); [Invalid] additionally carries the two decomposed
 * sub-checks purely so the UI can show the user WHICH check failed. For an
 * app-generated roll both sub-checks always pass, so the status is [Valid].
 */
sealed interface VerifyStatus {
    /** Both the commitment-hash check AND the recomputed-value check passed. */
    data object Valid : VerifyStatus

    /**
     * At least one sub-check failed.
     * @param hashOk  true iff `serverSeedHash(serverSeed) == roll.serverSeedHash`.
     * @param valueOk true iff the recomputed face equals `roll.face`.
     */
    data class Invalid(val hashOk: Boolean, val valueOk: Boolean) : VerifyStatus
}

/**
 * The explicit COMMITTED → ROLLING → REVEALED state machine (ROLL-02).
 *
 * A `sealed interface` makes illegal in-between states unrepresentable. There is
 * NO fourth `Loading`/`Idle` state — the CONTEXT-locked 3-state contract renders
 * [Committed] synchronously. Verify is a
 * nullable field of [Revealed], not a fourth state.
 */
sealed interface RollState {
    /** Pre-roll: the commitment hash is shown BEFORE the result (ROLL-01). */
    data class Committed(val serverSeedHash: String) : RollState

    /** Transient roll-in-progress state (ROLL-04); a real state so the UI can animate it. */
    data object Rolling : RollState

    /**
     * Post-roll: the full revealed tuple (ROLL-03) plus an optional verify result.
     * [verify] is null until the user presses "Verificar".
     */
    data class Revealed(val roll: Roll, val verify: VerifyStatus?) : RollState
}
