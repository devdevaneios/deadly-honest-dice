package com.app.deadlyhonestdice.presentation.roll

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.deadlyhonestdice.data.Roll
import com.app.deadlyhonestdice.data.RollStore
import com.app.deadlyhonestdice.logic.ProvablyFairRNG
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.SecureRandom

/**
 * Drives the provably-fair roll ceremony COMMITTED → ROLLING → REVEALED (ROLL-02).
 *
 * All crypto flows through the injected [ProvablyFairRNG] (CORE-04 single path);
 * the nonce is persisted BEFORE the roll is computed (CORE-02, see [onRoll]).
 * [serverSeedProvider] and [clientSeedProvider] are injectable so tests can force
 * golden-vector seeds for deterministic assertions.
 */
class RollViewModel(
    private val rng: ProvablyFairRNG,
    private val store: RollStore,
    private val clientSeedProvider: ClientSeedProvider,
    private val serverSeedProvider: () -> String = { SecureRandom().nextHex32() },
) : ViewModel() {

    /** The live serverSeed backing the current [RollState.Committed] commitment. */
    private var currentServerSeed: String = ""

    /**
     * MD-02 race guard: `true` once the user has triggered a roll. Set synchronously
     * as the FIRST statement in [onRoll] (before any suspension), so it takes effect
     * immediately regardless of coroutine scheduling — same shape as the [onRoll]
     * re-entry guard (M-01 / LW-01) above, a guard flag added without touching the
     * crypto path. Consulted by [init]'s rehydration `launch` so a stale persisted
     * roll completing its async read AFTER the user already started a fresh roll can
     * never clobber the live `_state` with old data.
     */
    private var userInteracted: Boolean = false

    private val _state = MutableStateFlow<RollState>(freshCommitted())
    val state: StateFlow<RollState> = _state.asStateFlow()

    init {
        // Rehydrate to Revealed if a last-roll tuple was persisted (Pattern 5).
        // Async — never blocks the constructor; the initial Committed shows first.
        viewModelScope.launch {
            store.lastRoll()?.let { last ->
                // MD-02: a user-initiated roll started before this suspend point
                // resolves always wins — never clobber it with the stale persisted roll.
                if (!userInteracted) {
                    _state.value = RollState.Revealed(last, verify = null)
                }
            }
        }
    }

    /**
     * Rotate to a fresh serverSeed and return its commitment (ROLL-01). Computed
     * synchronously — SecureRandom is instant and no DataStore read is needed to
     * commit.
     */
    private fun freshCommitted(): RollState.Committed {
        currentServerSeed = serverSeedProvider()
        return RollState.Committed(rng.serverSeedHash(currentServerSeed))
    }

    /**
     * The COMMITTED → ROLLING → REVEALED transition, or — when already REVEALED —
     * a non-destructive reset to a fresh COMMITTED (ROLL-02). A
     * no-op while ROLLING: a re-entry guard blocks a duplicate in-flight roll (M-01 / LW-01).
     *
     * CORE-02 ordering is load-bearing: the clientSeed is snapshot-frozen and the
     * nonce is PERSISTED via [RollStore.nextNonce] BEFORE the roll is computed, so
     * the exact (serverSeed, clientSeed, nonce) bytes hashed are the same bytes
     * later revealed and persisted (Pattern 3). Never logs the live seeds.
     */
    fun onRoll() {
        userInteracted = true // MD-02: synchronous, before any suspension — see field doc
        val s = _state.value
        if (s is RollState.Revealed) {
            _state.value = freshCommitted()
            return
        }
        // Re-entry guard (M-01 / LW-01): ignore a roll trigger while a roll is already in
        // flight. A shake or a second tap landing in the ROLLING window — between (2) and
        // the nextNonce() suspend at (3) — would otherwise launch a duplicate coroutine
        // and double-consume the nonce (distinct nonces, both verify, but one is silently
        // skipped and the shown roll differs from the persisted one). Race-free because
        // every onRoll caller is marshaled to the main thread (sensor events via a main
        // Handler), so _state is already ROLLING here when a second caller checks.
        if (s is RollState.Rolling) return
        viewModelScope.launch {
            val clientSeed = clientSeedProvider.sample()   // (1) snapshot-freeze the entropy
            _state.value = RollState.Rolling               // (2) enter the transient state
            val nonce = store.nextNonce()                  // (3) PERSIST nonce BEFORE the roll (CORE-02)
            val (face, hashHex) = rng.rollWithHash(currentServerSeed, clientSeed, nonce) // (4) compute
            val roll = Roll(                               // (5) assemble the revealed tuple (ROLL-03)
                serverSeed = currentServerSeed,
                serverSeedHash = rng.serverSeedHash(currentServerSeed),
                clientSeed = clientSeed,
                nonce = nonce,
                face = face,
                hashHex = hashHex,
            )
            store.saveLastRoll(roll)                       // (6) one atomic persist
            _state.value = RollState.Revealed(roll, verify = null) // (7) reveal
        }
    }

    /**
     * Local verify of the currently revealed tuple (VERIFY-01). The overall
     * verdict routes through the single canonical [ProvablyFairRNG.verify]
     * (CORE-04); on failure the two sub-checks are recomputed only so the UI can
     * truthfully show WHICH check failed. No-op unless
     * currently REVEALED.
     */
    fun onVerify() {
        val current = _state.value as? RollState.Revealed ?: return
        _state.value = current.copy(verify = verifyRoll(current.roll, rng))
    }
}
