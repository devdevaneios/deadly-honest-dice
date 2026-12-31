package com.app.deadlyloudmouthdice.presentation.roll

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import java.util.Locale
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.app.deadlyloudmouthdice.core.R
import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.data.Roll
import com.app.deadlyloudmouthdice.presentation.theme.DeadlyLoudmouthDiceTheme
import com.app.deadlyloudmouthdice.presentation.theme.HighlightAmber
import com.app.deadlyloudmouthdice.presentation.theme.SuccessGreen
import com.app.deadlyloudmouthdice.sync.CARD_TAP_GUARD_MS
import com.app.deadlyloudmouthdice.sync.PeerCard
import com.app.deadlyloudmouthdice.sync.heldCard

/**
 * The on-watch commit → roll → reveal → verify ceremony (ROLL-01..04, VERIFY-02).
 *
 * A single state-driven Wear Compose screen: [RollViewModel] exposes a
 * `StateFlow<RollState>` and this Composable renders exactly ONE presentation per
 * state (UI-SPEC "State-Driven Ceremony"). State is collected with
 * [collectAsStateWithLifecycle] (the lifecycle-aware collector) so ambient/background
 * frames stop collecting — the Wear battery-correct idiom (02-RESEARCH anti-pattern note).
 *
 * The full-width roll [EdgeButton] is the single primary action and lives at the
 * scaffold level (outside the state dispatch); it is disabled only during the
 * transient [RollState.Rolling]. The `when(state)` drives ONLY the scrollable content.
 */
@Composable
fun CeremonyScreen(
    viewModel: RollViewModel,
    motionSource: MotionEntropySource,
    peerCard: PeerCard?,
    onLocalRoll: () -> Unit,
    onOpenPeer: (HistoryEntry) -> Unit,
    onHelpClick: () -> Unit,
    onHistoryClick: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val hapticDispatcher = remember(context, hapticFeedback) {
        HapticDispatcher(context, hapticFeedback)
    }

    // UX-02 roll/reveal animation (Rolling Animation handoff): RollState.Rolling is a
    // data object with no face, and the ViewModel flips to Revealed near-instantly
    // (CORE-02's nonce persist is the only real suspend) — so the 800ms tumble + 700ms
    // reveal cross-fade both play here as a UI-only overlay ON TOP of the already-
    // Revealed state, never by delaying the ViewModel/state machine (both stay exactly
    // as documented/tested). rollProgress drives the die face/wobble schedule; once it
    // settles, the Reveal haptic fires and revealProgress cross-fades the die out /
    // numeral+quip+detail in. showRollAnimation gates the overlay AND re-roll
    // interaction (tap + shake) — see guardedOnRoll below.
    val rollProgress = remember { Animatable(0f) }
    val revealProgress = remember { Animatable(0f) }
    var showRollAnimation by remember { mutableStateOf(false) }

    // Single choke point for every UI-triggered reroll (tap + shake): while the roll/
    // reveal animation is playing, swallow the trigger instead of forwarding it to the
    // ViewModel — onRoll() on an already-Revealed state starts a FRESH commit cycle
    // (see RollViewModel.onRoll), which would yank the animation's Roll out from under
    // it mid-flight. It is also where a user roll is recorded (rollRequested): the
    // Rolling state can be conflated away before it is ever composed, so the tumble and
    // haptics must not depend on seeing a Rolling frame.
    var rollRequested by remember { mutableStateOf(false) }
    // The partner card on screen; it trails peerCard while this screen is busy.
    var shown by remember { mutableStateOf(peerCard) }
    // When the card last appeared, changed or went: content taps that roll wait it out.
    var cardChangedAt by remember { mutableLongStateOf(0L) }
    // Seeded with the card already there, so coming back to the ceremony stays silent.
    var announced by remember { mutableStateOf(peerCard?.entry?.roll?.hashHex) }
    val guardedOnRoll: () -> Unit = {
        if (!showRollAnimation) {
            if (viewModel.state.value is RollState.Committed) {
                rollRequested = true
                // Cleared here too: a roll arriving in this frame would hide the null from heldCard.
                if (shown != null) cardChangedAt = SystemClock.uptimeMillis()
                shown = null
                onLocalRoll()
            }
            viewModel.onRoll()
        }
    }
    // The card moves the content under the finger; the EdgeButton and the shake are not guarded.
    val onContentRoll: () -> Unit = {
        if (SystemClock.uptimeMillis() - cardChangedAt >= CARD_TAP_GUARD_MS) guardedOnRoll()
    }

    // UX-02 Committed re-skin: the server hash moves off the default view into a
    // revealable panel (a discrete "ver hash" pill), toggled by tapping the commit
    // area itself. Hoisted here (not local to CommittedContent) because the EdgeButton
    // (a sibling, not a child) and the shake both need to stop rolling while the panel is open
    // (same rationale as disabling it during Rolling: avoid an accidental roll while
    // the user is mid-read on the hash). Reset on any transition away from Committed
    // so a stale "revealed" flag can't leak into a later commit cycle.
    var hashRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        if (state !is RollState.Committed) hashRevealed = false
    }
    // UX-02 Revealed re-skin: same technique as hashRevealed above — the 4 technical
    // seed fields move off the default view into a revealable panel behind a single
    // "detalhes técnicos" pill, so the default Revealed view reads as numeral + quip +
    // Verify (human) instead of a raw-hex dump. Hoisted for the same reason: no
    // roll from the EdgeButton or a shake while the panel is open.
    var detailsRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        if (state !is RollState.Revealed) detailsRevealed = false
    }

    // SENSOR-05: register the accelerometer on RESUME, unregister on PAUSE/dispose —
    // no background sensor drain. The shake fires the SAME (guarded) roll trigger as
    // the button/tap (SENSOR-01), except with a panel open: raising the wrist to read must not
    // roll. onShake is passed INTO register (not a composition-time var).
    LifecycleResumeEffect(Unit) {
        motionSource.register(context, onShake = { if (!hashRevealed && !detailsRevealed) guardedOnRoll() })
        onPauseOrDispose { motionSource.unregister() }
    }

    // ROLL-05 / UX-03: rollRequested distinguishes a user roll from a Committed->Revealed
    // cold-start rehydration (RESEARCH.md Pitfall 2, MD-02) — a naive "state is Revealed"
    // check would fire the roll animation/haptic on app relaunch. previousState only tells
    // whether the Roll haptic already fired on a composed Rolling frame.
    var previousState by remember { mutableStateOf<RollState?>(null) }

    // Flicker fix: showRollAnimation must flip to true in the SAME composition pass
    // that state becomes Revealed, not inside the LaunchedEffect coroutine below (which
    // only resumes AFTER that composition has already rendered). Deciding it here,
    // synchronously, from rollRequested, means RevealedContent's
    // very first frame already renders in "animating" mode — no intervening frame where
    // the final result flashes at full opacity before the tumble/cross-fade takes over.
    if (rollRequested && state is RollState.Revealed) {
        showRollAnimation = true
    }
    if (state is RollState.Committed) {
        showRollAnimation = false
    }
    val card = heldCard(shown, peerCard, rollRequested || showRollAnimation || hashRevealed || detailsRevealed)
    val cardHash = card?.entry?.roll?.hashHex
    if (cardHash != shown?.entry?.roll?.hashHex) cardChangedAt = SystemClock.uptimeMillis()
    shown = card
    LaunchedEffect(cardHash) {
        if (cardHash != null && cardHash != announced) {
            announced = cardHash
            // The Roll tick is not felt on the wrist (Galaxy Watch7).
            hapticDispatcher.fire(HapticEvent.Reveal)
        }
    }

    // SENSOR-03 timing (RESEARCH Pitfall 2): reset the entropy pool exactly at the
    // Committed transition, so only motion AFTER the commitment is shown is ever folded
    // into the frozen clientSeed. Resetting at sample() would leak REVEALED-screen motion
    // into the next cycle. Extended here (same idiom, same block) with the roll/reveal
    // animation + haptic transition watcher rather than a parallel LaunchedEffect.
    // Keyed on the state kind + roll, not the whole state: a verify on the same roll must
    // never cancel and replay a running tumble.
    // The progress values are reset while Committed so the first animating frame of a roll
    // is the tumble start, not the previous roll's settled frame (result flash, G-07-1/G-07-2).
    val current = state
    LaunchedEffect(current::class, (current as? RollState.Revealed)?.roll) {
        val prev = previousState
        if (current is RollState.Committed) {
            motionSource.resetPool()
            rollProgress.snapTo(0f)
            revealProgress.snapTo(0f)
        }
        // Roll haptic once per request: on the Rolling frame, or on Revealed when no Rolling
        // frame was composed (the Rolling run fires and sets previousState with no suspension).
        if (rollRequested &&
            (current is RollState.Rolling || (current is RollState.Revealed && prev !is RollState.Rolling))
        ) {
            hapticDispatcher.fire(HapticEvent.Roll)
        }
        if (rollRequested && current is RollState.Revealed) {
            // Before the tumble: the Committed reset may have been cancelled, and a stale 1f shows the result.
            revealProgress.snapTo(0f)
            rollProgress.snapTo(0f)
            rollProgress.animateTo(1f, tween(durationMillis = 800, easing = LinearEasing))
            hapticDispatcher.fire(HapticEvent.Reveal)
            revealProgress.animateTo(1f, tween(durationMillis = 700, easing = LinearEasing))
            rollRequested = false
            showRollAnimation = false
        }
        previousState = current
    }

    // UX-03: Valid/Invalid haptics fire exactly on the verify field's null->non-null
    // transition, tracked independently of the state watcher above via its own
    // previousVerify — a second, separately-scoped LaunchedEffect keyed on the verify
    // field specifically (RESEARCH.md Pattern 1). Seeded from the current state so
    // re-entering composition (back from History/Help) never replays a verdict.
    var previousVerify by remember {
        mutableStateOf((viewModel.state.value as? RollState.Revealed)?.verify)
    }
    LaunchedEffect((state as? RollState.Revealed)?.verify) {
        val verify = (state as? RollState.Revealed)?.verify
        if (previousVerify == null && verify != null) {
            when (verify) {
                is VerifyStatus.Valid -> hapticDispatcher.fire(HapticEvent.Valid)
                is VerifyStatus.Invalid -> hapticDispatcher.fire(HapticEvent.Invalid)
            }
        }
        previousVerify = verify
    }

    CeremonyContent(
        state = state,
        showRollAnimation = showRollAnimation,
        rollProgress = rollProgress.value,
        revealProgress = revealProgress.value,
        onRoll = guardedOnRoll,
        onVerify = { if (!showRollAnimation) viewModel.onVerify() },
        onHelpClick = onHelpClick,
        onHistoryClick = onHistoryClick,
        hashRevealed = hashRevealed,
        onToggleHash = { hashRevealed = !hashRevealed },
        detailsRevealed = detailsRevealed,
        onToggleDetails = { detailsRevealed = !detailsRevealed },
        peerCard = card,
        onOpenPeer = onOpenPeer,
        onContentRoll = onContentRoll,
    )
}

/**
 * Stateless host: takes the current [RollState] + the two ceremony callbacks so it is
 * previewable with literal sample data (no ViewModel needed in previews).
 */
@Composable
private fun CeremonyContent(
    state: RollState,
    onRoll: () -> Unit,
    onVerify: () -> Unit,
    onHelpClick: () -> Unit,
    onHistoryClick: () -> Unit,
    showRollAnimation: Boolean = false,
    rollProgress: Float = 0f,
    revealProgress: Float = 0f,
    hashRevealed: Boolean = false,
    onToggleHash: () -> Unit = {},
    detailsRevealed: Boolean = false,
    onToggleDetails: () -> Unit = {},
    peerCard: PeerCard? = null,
    onOpenPeer: (HistoryEntry) -> Unit = {},
    onContentRoll: () -> Unit = onRoll,
) {
    // Every RollState opens at the top. The list centres its single item, which put a tall
    // one partly under the clock; the huge offset is clamped to the top when measured.
    // A new or replaced partner card opens at the top too.
    val listState = key(state::class, peerCard?.entry?.roll?.hashHex) {
        rememberTransformingLazyColumnState(initialAnchorItemScrollOffset = 100_000)
    }
    Box(modifier = Modifier.fillMaxSize()) {
        AppScaffold {
            ScreenScaffold(
                scrollState = listState,
                edgeButton = {
                    EdgeButton(
                        onClick = onRoll,
                        enabled = state !is RollState.Rolling && !hashRevealed && !detailsRevealed && !showRollAnimation,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) { Text(stringResource(R.string.roll_cta)) }
                },
            ) { contentPadding ->
                val configuration = LocalConfiguration.current
                val layoutDirection = LocalLayoutDirection.current
                // Round screens: a fixed-size 48dp square touch target at the literal
                // top-right corner needs its own OUTER corner (not just each edge
                // independently) to clear the visible circle. For a symmetric inset x on
                // both axes, the corner clears the circle when x >= (1 - 1/sqrt(2)) of the
                // screen diameter (~14.65%); 18% adds ~6dp of safety margin on a typical
                // 192dp round screen. Square screens have zero curvature loss at their
                // literal right-angle corners, so ScreenScaffold's own list contentPadding
                // IS the architecturally correct safe-area value to reuse there.
                val cornerTopInset = if (configuration.isScreenRound) {
                    (configuration.screenHeightDp * 0.18f).dp
                } else {
                    contentPadding.calculateTopPadding()
                }
                val cornerEndInset = if (configuration.isScreenRound) {
                    (configuration.screenWidthDp * 0.18f).dp
                } else {
                    contentPadding.calculateEndPadding(layoutDirection)
                }
                val cornerStartInset = if (configuration.isScreenRound) {
                    (configuration.screenWidthDp * 0.18f).dp
                } else {
                    contentPadding.calculateStartPadding(layoutDirection)
                }
                // The item already sits inside contentPadding: subtract it from the screen insets.
                val entryTop = (cornerTopInset - contentPadding.calculateTopPadding()).coerceAtLeast(0.dp)
                val entryEnd = (cornerEndInset - contentPadding.calculateEndPadding(layoutDirection)).coerceAtLeast(0.dp)
                val entryStart = (cornerStartInset - contentPadding.calculateStartPadding(layoutDirection)).coerceAtLeast(0.dp)
                // The card is wider than the gap between the circles: 12% from each round edge.
                val cardInset = if (configuration.isScreenRound) (configuration.screenWidthDp * 0.12f).dp else 0.dp
                val cardStart = (cardInset - contentPadding.calculateStartPadding(layoutDirection)).coerceAtLeast(0.dp)
                val cardEnd = (cardInset - contentPadding.calculateEndPadding(layoutDirection)).coerceAtLeast(0.dp)
                TransformingLazyColumn(contentPadding = contentPadding, state = listState) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Always composed: a live region inserted together with its text may stay silent.
                            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                                peerCard?.let { card ->
                                    // A new node per roll: the same face twice would change no text, so say nothing.
                                    key(card.entry.roll.hashHex) {
                                        WearPeerCard(
                                            card = card,
                                            onClick = { onOpenPeer(card.entry) },
                                            modifier = Modifier.padding(start = cardStart, top = entryTop, end = cardEnd, bottom = 8.dp),
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                when (val s = state) {
                                    is RollState.Committed -> {
                                        CommittedContent(
                                            serverSeedHash = s.serverSeedHash,
                                            hashRevealed = hashRevealed,
                                            onToggleHash = onToggleHash,
                                            onRoll = onContentRoll,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }

                                    RollState.Rolling -> {
                                        RollingContent(
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }

                                    is RollState.Revealed -> {
                                        RevealedContent(
                                            roll = s.roll,
                                            verify = s.verify,
                                            detailsRevealed = detailsRevealed,
                                            onToggleDetails = onToggleDetails,
                                            showRollAnimation = showRollAnimation,
                                            rollProgress = rollProgress,
                                            revealProgress = revealProgress,
                                            onVerify = onVerify,
                                            onRoll = onContentRoll,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }

                                // UX-06 / HIST-03 entry points: the list's single item carries them, so they
                                // exist in every RollState (hash panel closed) and scroll away WITH the
                                // content. Pinned over the list they covered the text and buttons passing under them
                                // (supersedes G-04-5b). Muted tint so they never compete with the amber
                                // numeral or CTA buttons; 26dp circles keep clear of the round bezel.
                                // Not over the open hash panel: it is too short to scroll, so the
                                // circles would hide hash digits for good.
                                if (!hashRevealed) {
                                    val helpEntryDesc = stringResource(R.string.cd_help_entry)
                                    // 48dp min-touch-target box (UI-SPEC contract) wrapping the 26dp visual
                                    // circle unchanged — the circle stays small for round-bezel clearance
                                    // (see cornerTopInset/cornerEndInset math above). The extra tappable
                                    // margin is aligned TopEnd inside this box (same corner as the outer
                                    // padding), so the visual circle's own top-right corner lands exactly
                                    // where it did before — zero visual position change, only the tappable
                                    // area grows toward the screen center (never toward the bezel).
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = entryTop, end = entryEnd)
                                            .size(48.dp)
                                            .clickable(onClick = onHelpClick)
                                            .semantics { contentDescription = helpEntryDesc },
                                        contentAlignment = Alignment.TopEnd,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_help),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }

                                    // History entry (HIST-03): mirror of the "?" entry at top-start, same
                                    // 48dp target / 26dp circle / inset math.
                                    val historyEntryDesc = stringResource(R.string.cd_history_entry)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(top = entryTop, start = entryStart)
                                            .size(48.dp)
                                            .clickable(onClick = onHistoryClick)
                                            .semantics { contentDescription = historyEntryDesc },
                                        contentAlignment = Alignment.TopStart,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_history),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The live phone roll: face, origin and the verdict computed on arrival (icon, word and color). */
@Composable
private fun WearPeerCard(card: PeerCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val isValid = card.verify is VerifyStatus.Valid
    val verdict = stringResource(if (isValid) R.string.verify_valid else R.string.verify_invalid)
    val verdictDesc = stringResource(R.string.cd_verify_prefix, verdict)
    val verdictColor = if (isValid) SuccessGreen else colors.error
    val openLabel = stringResource(R.string.cd_open_details)
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
        // Card has no click-label parameter.
        modifier = modifier.fillMaxWidth().semantics { onClick(label = openLabel, action = null) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.cd_result, card.entry.roll.face),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_smartphone),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.rolled_on_phone),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    painter = painterResource(if (isValid) R.drawable.ic_check else R.drawable.ic_close),
                    contentDescription = null,
                    tint = verdictColor,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = verdict,
                    style = MaterialTheme.typography.titleMedium,
                    color = verdictColor,
                    modifier = Modifier.weight(1f, fill = false).semantics { contentDescription = verdictDesc },
                )
            }
        }
    }
}

/**
 * COMMITTED: the commitment hash is shown BEFORE any result (ROLL-01), but per the
 * UX-02 Committed re-skin it is no longer always-visible — it moved off the default
 * view into a revealable panel behind a "ver hash" pill, so the default state reads
 * as a human message (die glyph + title + caption) instead of a technical dump. The
 * `serverSeedHash` itself is still shown IN FULL (never truncated) once revealed, so
 * it stays cross-checkable (ROLL-01 invariant unchanged — only its visibility gate
 * moved).
 *
 * Tapping the area routes to onRoll() normally; while the hash panel is open, the
 * SAME tap instead closes the panel (onToggleHash) rather than rolling — "tap
 * outside to close" reads naturally since there is no separate overlay to tap
 * outside of, just this same card.
 */
@Composable
private fun CommittedContent(
    serverSeedHash: String,
    hashRevealed: Boolean,
    onToggleHash: () -> Unit,
    onRoll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        // SENSOR-02: the commitment area is a tap target routing to the SAME onRoll()
        // the EdgeButton uses — no new roll path. Full TalkBack polish is Phase 4.
        modifier = modifier
            .clickable { if (hashRevealed) onToggleHash() else onRoll() }
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (hashRevealed) {
            Text(
                text = stringResource(R.string.commitment_hash_heading).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.06.em),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = serverSeedHash,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(
                modifier = Modifier
                    .size(width = 28.dp, height = 1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Text(
                text = stringResource(R.string.commitment_tap_to_close),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Icon(
                // Reuses the splash/launcher die glyph (same asset, no duplicate) for
                // visual continuity between cold-start and this screen.
                painter = painterResource(R.drawable.splash_icon),
                contentDescription = null,
                tint = HighlightAmber,
                modifier = Modifier.size(48.dp),
            )
            Text(
                // UX-02: uppercase + widened tracking reads as a formal, verification-grade
                // label at a glance (visual-identity kit typography deviation #2).
                text = stringResource(R.string.commitment_title).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 0.04.em),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.commitment_caption),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            // 48dp min-touch-target: clickable lives on this outer Box so the pill's tap
            // area meets the touch-target contract without growing the pill's own visual
            // footprint (nested Row below stays purely cosmetic, sized to its content).
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleHash),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_reveal_hash),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = stringResource(R.string.commitment_reveal_hash),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// --- Die glyph + roll/reveal animation math (UX-02, "Rolling Animation" handoff) ---

/**
 * The rolling-die glyph — rounded-square outline (bounds 30..78 of a 108-unit grid,
 * rx10, stroke 4) + circular pips (r5.5), matching `splash_icon.xml`/the launcher icon
 * pixel-for-pixel. Drawn on a [Canvas] rather than a static vector because face,
 * rotation, and scale all change every frame during the roll animation below.
 */
@Composable
private fun DieGlyph(
    face: Int,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val gridScale = size.width / 108f
        drawRoundRect(
            color = HighlightAmber,
            topLeft = Offset(30f * gridScale, 30f * gridScale),
            size = Size(48f * gridScale, 48f * gridScale),
            cornerRadius = CornerRadius(10f * gridScale, 10f * gridScale),
            style = Stroke(width = 4f * gridScale),
        )
        val pips = DIE_FACE_PIPS[face] ?: DIE_FACE_PIPS.getValue(6)
        pips.forEach { p ->
            drawCircle(
                color = HighlightAmber,
                radius = 5.5f * gridScale,
                center = Offset(p.x * gridScale, p.y * gridScale),
            )
        }
    }
}

/**
 * ROLLING: an explicit, real transient state (ROLL-04). This state's OWN on-screen
 * duration is whatever the ViewModel's suspend chain takes (near-instant — see
 * CeremonyScreen's comment on why the real tumble animation lives in Revealed, not
 * here) — this glyph is just what's visible for that brief, uncontrolled window
 * before the animated overlay takes over. Static (schedule's t=0 frame), not
 * interactive.
 */
@Composable
private fun RollingContent(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        DieGlyph(
            face = 2,
            modifier = Modifier.size(64.dp),
        )
    }
}

/**
 * REVEALED: the drawn value as a NUMERAL 1–6 (accent, largest text — UI-SPEC Display
 * role) followed by the full revealed tuple. serverSeed / clientSeed / nonce / hashHex
 * are shown IN FULL, monospace, wrapping — Phase 2 success criterion 3 requires the
 * user to SEE the revealed seeds (never truncated, never semantics-only). The inline
 * verify button triggers local verification.
 *
 * Merged semantics (VERIFY-02 / UX-04 groundwork): the numeral carries a combined
 * `contentDescription` that folds in the verify verdict once verified, so TalkBack
 * reads the result together with its verdict ("Resultado 4. Verificação: confere.")
 * rather than the numeral in isolation. (A single cross-widget merge spanning the
 * seeds between them is not achievable within separate TalkBack subtrees — full
 * single-utterance TalkBack polish is Phase 4; this is the groundwork.)
 */
@Composable
private fun RevealedContent(
    roll: Roll,
    verify: VerifyStatus?,
    onVerify: () -> Unit,
    onRoll: () -> Unit,
    modifier: Modifier = Modifier,
    detailsRevealed: Boolean = false,
    onToggleDetails: () -> Unit = {},
    showRollAnimation: Boolean = false,
    rollProgress: Float = 0f,
    revealProgress: Float = 0f,
) {
    // Combined result+quip+verdict description (VERIFY-02 / QUIP-01/02/04 / UX-04):
    // result never read in isolation from its verdict once verified. Copy externalized
    // (no hardcoded a11y strings).
    val verdictLabel: String? = when (verify) {
        null -> null
        is VerifyStatus.Valid -> stringResource(R.string.verify_valid)
        is VerifyStatus.Invalid -> stringResource(R.string.verify_invalid)
    }
    val resultDesc = stringResource(R.string.cd_result, roll.face)

    // QUIP-01/02/04: the ONE quip lookup site for this phase — the resolved string is
    // reused for BOTH the QuipBubble render and the merged contentDescription below,
    // never a second independent lookup (UI-SPEC Anti-Pattern).
    val quips = stringArrayResource(R.array.dice_quips).toList()
    val quipText: String? = remember(roll.hashHex, quips) { selectQuip(roll.hashHex, roll.face, quips) }

    // Fixed order result -> quip -> verdict; each segment is simply omitted when absent
    // (UX-04) rather than reading a broken/empty placeholder. stringResource() calls
    // stay directly in this @Composable's body (not inside a StringBuilder lambda) so
    // they remain valid Composable invocations.
    val verdictDesc: String? = if (verdictLabel != null) {
        stringResource(R.string.cd_verify_prefix, verdictLabel)
    } else {
        null
    }
    val numeralDesc = listOfNotNull(resultDesc, quipText?.replace('\n', ' '), verdictDesc).joinToString(". ")

    // UX-02 roll/reveal animation: both frames are pure derivations of the two
    // progress floats (see rollFrameAt/revealFrameAt) — no extra state needed. Outside
    // showRollAnimation (normal steady state, or before the very first roll of a cold
    // start) everything renders at full opacity/scale exactly as before this change.
    val rollFrame = rollFrameAt(rollProgress, finalFace = roll.face)
    val revealFrame = revealFrameAt(revealProgress)
    val dieAlpha = if (showRollAnimation) revealFrame.dieAlpha else 0f
    val dieScale = rollFrame.scale * revealFrame.dieScale
    val numeralAlpha = if (showRollAnimation) revealFrame.numeralAlpha else 1f
    val numeralScale = if (showRollAnimation) revealFrame.numeralScale else 1f
    val quipFrame = if (showRollAnimation) revealFrame else revealFrameAt(1f)
    val detailAlpha = if (showRollAnimation) revealFrame.detailAlpha else 1f

    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Die + numeral share ONE layout slot (Box, not flow siblings) — the die is a
        // cross-fading overlay sized to the numeral's own footprint, matching the
        // handoff's `position:absolute` die (no layout jump when it fades out).
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (showRollAnimation && dieAlpha > 0.01f) {
                DieGlyph(
                    face = rollFrame.face,
                    modifier = Modifier
                        .size(72.dp)
                        .alpha(dieAlpha)
                        .scale(dieScale)
                        .rotate(rollFrame.rotationDeg),
                )
            }
            Text(
                text = roll.face.toString(),
                // UX-02: tabular figures (no per-digit width shift) at 700 weight with
                // tight tracking (visual-identity kit typography deviation #1).
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02).em,
                    fontFeatureSettings = "tnum",
                ),
                color = HighlightAmber,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(numeralAlpha)
                    .scale(numeralScale)
                    // SENSOR-02: tapping the revealed numeral re-rolls via the SAME
                    // (guarded) onRoll as the EdgeButton — no new roll path. Disabled
                    // while the animation plays (showRollAnimation) so a tap can't
                    // race the ViewModel back into a fresh commit cycle mid-animation.
                    .let { if (showRollAnimation) it else it.clickable { onRoll() } }
                    .semantics { contentDescription = numeralDesc },
            )
        }

        // QUIP-01: rendered only in Revealed state, above the seed detail, near the
        // numeral. No semantics of its own — already folded into numeralDesc above.
        if (quipText != null) {
            // Up over the empty bottom of the numeral's line, so the tail almost touches the number.
            QuipBubble(text = quipText, frame = quipFrame, modifier = Modifier.pullUp(22.dp))
        }

        Column(
            modifier = Modifier.fillMaxWidth().alpha(detailAlpha),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // UX-02: the 4 raw seed fields are technical clutter for a non-expert user
            // by default — collapsed behind one "detalhes técnicos" pill (same reveal
            // technique as the Committed screen's hash panel). Full values are still
            // ALWAYS reachable, never truncated, never semantics-only (VERIFY-01/ROLL-03
            // invariant unchanged — only the default visibility moved).
            if (detailsRevealed) {
                SeedField(label = stringResource(R.string.label_server_seed), value = roll.serverSeed)
                SeedField(label = stringResource(R.string.label_client_seed), value = roll.clientSeed)
                SeedField(label = stringResource(R.string.label_nonce), value = roll.nonce.toString())
                SeedField(label = stringResource(R.string.label_result_hash), value = roll.hashHex)
            }
            // 48dp min-touch-target: clickable lives on this outer Box, same technique as
            // the Committed screen's "ver hash" pill — pill's own visual size is untouched.
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(enabled = !showRollAnimation, onClick = onToggleDetails),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_reveal_hash),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = stringResource(
                            if (detailsRevealed) R.string.hide_details else R.string.reveal_details,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Disabled while the details are still fading in (alpha does not block input);
            // same visual colors so the fade-in never flickers to a disabled look.
            Button(
                onClick = onVerify,
                enabled = !showRollAnimation,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.primary,
                    disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.verify_cta))
            }

            // VerifyStatus render (VERIFY-02): icon + text + color together, never color alone.
            if (verify != null) {
                VerifyStatusBlock(verify = verify, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * The verify verdict as ICON + TEXT + COLOR together — never color alone (VERIFY-02
 * hard rule). Valid → check icon + "Confere" + custom [SuccessGreen]; Invalid → close
 * icon + "Não confere" + `colorScheme.error`. Both decomposed sub-checks are shown and
 * reflect hashOk/valueOk truthfully so a colorblind or glancing user cannot misread the
 * verdict. Wrapped in `mergeDescendants` so TalkBack reads the block as one utterance.
 */
@Composable
internal fun VerifyStatusBlock(
    verify: VerifyStatus,
    modifier: Modifier = Modifier,
) {
    val isValid = verify is VerifyStatus.Valid
    val statusColor = if (isValid) SuccessGreen else MaterialTheme.colorScheme.error
    val iconRes = if (isValid) R.drawable.ic_check else R.drawable.ic_close
    val label = if (isValid) {
        stringResource(R.string.verify_valid)
    } else {
        stringResource(R.string.verify_invalid)
    }
    val hashOk = if (verify is VerifyStatus.Invalid) verify.hashOk else true
    val valueOk = if (verify is VerifyStatus.Invalid) verify.valueOk else true

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null, // folded into the merged parent semantics
                tint = statusColor,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = statusColor,
            )
        }
        SubCheckLine(text = stringResource(R.string.verify_subcheck_hash), ok = hashOk)
        SubCheckLine(text = stringResource(R.string.verify_subcheck_value), ok = valueOk)
    }
}

/**
 * One verify sub-check line: a pass/fail icon (check/close) + its label. The pass/fail
 * signal is carried by BOTH the icon shape AND its color (never color alone) so each
 * sub-check is legible without color perception.
 */
@Composable
private fun SubCheckLine(
    text: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (ok) SuccessGreen else MaterialTheme.colorScheme.error
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(if (ok) R.drawable.ic_check else R.drawable.ic_close),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * One reveal field: a body label above its full monospace hex/numeric value (wrapping).
 * Used for the revealed seeds — value is displayed in full for on-device verifiability.
 */
@Composable
internal fun SeedField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}

// --- Sample data + previews (literal sample Roll; no ViewModel in previews) ---

private val SAMPLE_ROLL = Roll(
    serverSeed = "a".repeat(64),
    serverSeedHash = "b".repeat(64),
    clientSeed = "c".repeat(64),
    nonce = 1,
    face = 4,
    hashHex = "d".repeat(64),
)

private val SAMPLE_CARD = PeerCard(HistoryEntry(SAMPLE_ROLL, atMillis = 0), VerifyStatus.Valid)

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun CommittedPreview() {
    DeadlyLoudmouthDiceTheme {
        CeremonyContent(
            state = RollState.Committed(serverSeedHash = "b".repeat(64)),
            onRoll = {},
            onVerify = {},
            onHelpClick = {},
            onHistoryClick = {},
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun RollingPreview() {
    DeadlyLoudmouthDiceTheme {
        CeremonyContent(
            state = RollState.Rolling,
            onRoll = {},
            onVerify = {},
            onHelpClick = {},
            onHistoryClick = {},
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun RevealedPreview() {
    DeadlyLoudmouthDiceTheme {
        CeremonyContent(
            state = RollState.Revealed(roll = SAMPLE_ROLL, verify = null),
            onRoll = {},
            onVerify = {},
            onHelpClick = {},
            onHistoryClick = {},
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun VerifiedValidPreview() {
    DeadlyLoudmouthDiceTheme {
        CeremonyContent(
            state = RollState.Revealed(roll = SAMPLE_ROLL, verify = VerifyStatus.Valid),
            onRoll = {},
            onVerify = {},
            onHelpClick = {},
            onHistoryClick = {},
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun VerifiedInvalidPreview() {
    DeadlyLoudmouthDiceTheme {
        CeremonyContent(
            state = RollState.Revealed(
                roll = SAMPLE_ROLL,
                verify = VerifyStatus.Invalid(hashOk = true, valueOk = false),
            ),
            onRoll = {},
            onVerify = {},
            onHelpClick = {},
            onHistoryClick = {},
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun CommittedCardPreview() {
    DeadlyLoudmouthDiceTheme {
        CeremonyContent(
            state = RollState.Committed(serverSeedHash = "b".repeat(64)),
            onRoll = {},
            onVerify = {},
            onHelpClick = {},
            onHistoryClick = {},
            peerCard = SAMPLE_CARD,
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun RevealedCardPreview() {
    DeadlyLoudmouthDiceTheme {
        CeremonyContent(
            state = RollState.Revealed(roll = SAMPLE_ROLL, verify = null),
            onRoll = {},
            onVerify = {},
            onHelpClick = {},
            onHistoryClick = {},
            peerCard = SAMPLE_CARD,
        )
    }
}
