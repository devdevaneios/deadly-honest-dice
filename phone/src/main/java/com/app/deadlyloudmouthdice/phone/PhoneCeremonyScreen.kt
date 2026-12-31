package com.app.deadlyloudmouthdice.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.deadlyloudmouthdice.core.R
import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.data.Roll
import com.app.deadlyloudmouthdice.presentation.roll.DIE_FACE_PIPS
import com.app.deadlyloudmouthdice.presentation.roll.HapticDispatcher
import com.app.deadlyloudmouthdice.presentation.roll.HapticEvent
import com.app.deadlyloudmouthdice.presentation.roll.MotionEntropySource
import com.app.deadlyloudmouthdice.presentation.roll.RollState
import com.app.deadlyloudmouthdice.presentation.roll.RollViewModel
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatus
import com.app.deadlyloudmouthdice.presentation.roll.revealFrameAt
import com.app.deadlyloudmouthdice.presentation.roll.rollFrameAt
import com.app.deadlyloudmouthdice.presentation.roll.selectQuip
import com.app.deadlyloudmouthdice.sync.CARD_TAP_GUARD_MS
import com.app.deadlyloudmouthdice.sync.PeerCard
import com.app.deadlyloudmouthdice.sync.heldCard
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * The phone Provably Fair ceremony (PHONE-01..03): the Wear state/animation/haptic gate
 * block copied verbatim over the shared [RollViewModel], laid out as one M3 scrolling column
 * with the Roll button pinned in the bottom bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneCeremonyScreen(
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
    // The partner card on screen; it trails peerCard while a local roll plays.
    var shown by remember { mutableStateOf(peerCard) }
    // When the card last appeared, changed or went: content taps that roll wait it out.
    var cardChangedAt by remember { mutableLongStateOf(0L) }
    // Seeded with the card already there, so coming back to the ceremony stays silent.
    var announced by remember { mutableStateOf(peerCard?.entry?.roll?.hashHex) }
    val scrollState = rememberScrollState()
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
    // The card moves the die and the numeral under the finger; the button and the shake are not guarded.
    val onContentRoll: () -> Unit = {
        if (SystemClock.uptimeMillis() - cardChangedAt >= CARD_TAP_GUARD_MS) guardedOnRoll()
    }

    // SENSOR-05: register the accelerometer on RESUME, unregister on PAUSE/dispose —
    // no background sensor drain. The shake fires the SAME (guarded) roll trigger as
    // the button/tap (SENSOR-01); onShake is passed INTO register (not a
    // composition-time var).
    LifecycleResumeEffect(Unit) {
        motionSource.register(context, onShake = guardedOnRoll)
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
    val card = heldCard(shown, peerCard, rollRequested || showRollAnimation)
    val cardHash = card?.entry?.roll?.hashHex
    if (cardHash != shown?.entry?.roll?.hashHex) cardChangedAt = SystemClock.uptimeMillis()
    shown = card
    LaunchedEffect(cardHash) {
        if (cardHash != null && cardHash != announced) {
            announced = cardHash
            hapticDispatcher.fire(HapticEvent.Roll)
            scrollState.scrollTo(0)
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
    // re-entering composition (rotation, back from History/Help) never replays a verdict.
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

    val snackbarHostState = remember { SnackbarHostState() }
    val onCopy = rememberCopyAction(snackbarHostState)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    // Enabled in every RollState, including mid-animation.
                    IconButton(onClick = onHistoryClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = stringResource(R.string.cd_history_entry),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onHelpClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_help),
                            contentDescription = stringResource(R.string.cd_help_entry),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = guardedOnRoll,
                    enabled = state !is RollState.Rolling && !showRollAnimation,
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().heightIn(min = 56.dp),
                ) {
                    Text(stringResource(R.string.roll_cta))
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                // Always composed: a live region inserted together with its text may stay silent.
                Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    card?.let {
                        // A new node per roll: the same face twice would change no text, so say nothing.
                        key(it.entry.roll.hashHex) { PhonePeerCard(it, onClick = { onOpenPeer(it.entry) }) }
                    }
                }
                when (val s = state) {
                    is RollState.Committed -> CommittedBody(serverSeedHash = s.serverSeedHash, onRoll = onContentRoll)
                    RollState.Rolling -> RollingBody()
                    is RollState.Revealed -> RevealedBody(
                        roll = s.roll,
                        verify = s.verify,
                        onVerify = { if (!showRollAnimation) viewModel.onVerify() },
                        onRoll = onContentRoll,
                        onCopy = { l, v -> if (!showRollAnimation) onCopy(l, v) },
                        showRollAnimation = showRollAnimation,
                        rollProgress = rollProgress.value,
                        revealProgress = revealProgress.value,
                    )
                }
            }
        }
    }
}

/** The live watch roll: face, origin and the verdict computed on arrival (icon, word and color). */
@Composable
private fun PhonePeerCard(card: PeerCard, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val face = card.entry.roll.face
    val isValid = card.verify is VerifyStatus.Valid
    val verdict = stringResource(if (isValid) R.string.verify_valid else R.string.verify_invalid)
    val verdictDesc = stringResource(R.string.cd_verify_prefix, verdict)
    val verdictColor = if (isValid) colors.tertiary else colors.error
    Surface(
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        ListItem(
            // On the ListItem, which merges its own semantics: on the Surface TalkBack would see two nodes.
            modifier = Modifier.clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.cd_open_details),
                onClick = onClick,
            ),
            colors = ListItemDefaults.colors(containerColor = colors.surfaceContainer),
            leadingContent = { DieGlyph(face = face, color = colors.primary, modifier = Modifier.size(48.dp)) },
            headlineContent = {
                Text(
                    text = stringResource(R.string.cd_result, face),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
            },
            supportingContent = {
                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_watch),
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.rolled_on_watch),
                            style = MaterialTheme.typography.bodyMedium,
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
            },
        )
    }
}

@Composable
private fun CommittedBody(serverSeedHash: String, onRoll: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clickable(onClickLabel = stringResource(R.string.roll_cta), onClick = onRoll),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.splash_icon),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(160.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.commitment_title).uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 0.04.em),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.commitment_caption),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.phone_roll_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        Surface(color = colors.surfaceContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.commitment_hash_heading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = serverSeedHash,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurface,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RollingBody() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        DieGlyph(face = 2, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(160.dp))
    }
}

/**
 * The revealed roll: die/numeral slot with the shared tumble + cross-fade, quip, Verify,
 * verdict and the always-expanded technical details with post-reveal copy buttons.
 * `internal` so the history detail (07-03) renders the same layout with `onRoll = null`.
 */
@Composable
internal fun RevealedBody(
    roll: Roll,
    verify: VerifyStatus?,
    onVerify: () -> Unit,
    onRoll: (() -> Unit)?,
    onCopy: (label: String, value: String) -> Unit,
    modifier: Modifier = Modifier,
    showRollAnimation: Boolean = false,
    rollProgress: Float = 0f,
    revealProgress: Float = 0f,
    rolledAtMillis: Long? = null,
    originLabel: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val rollLabel = stringResource(R.string.roll_cta)

    // One quip lookup per roll, reused for the bubble and the merged description.
    val quips = stringArrayResource(R.array.dice_quips).toList()
    val quipText: String? = remember(roll.hashHex, quips) { selectQuip(roll.hashHex, quips) }
    val verdictLabel: String? = when (verify) {
        null -> null
        is VerifyStatus.Valid -> stringResource(R.string.verify_valid)
        is VerifyStatus.Invalid -> stringResource(R.string.verify_invalid)
    }
    val resultDesc = stringResource(R.string.cd_result, roll.face)
    val verdictDesc: String? = if (verdictLabel != null) stringResource(R.string.cd_verify_prefix, verdictLabel) else null
    val numeralDesc = listOfNotNull(resultDesc, quipText, verdictDesc).joinToString(". ")

    // Timing lives in :core (rollFrameAt/revealFrameAt); outside the animation everything is settled.
    val rollFrame = rollFrameAt(rollProgress, finalFace = roll.face)
    val revealFrame = revealFrameAt(revealProgress)
    val dieAlpha = if (showRollAnimation) revealFrame.dieAlpha else 0f
    val dieScale = rollFrame.scale * revealFrame.dieScale
    val numeralAlpha = if (showRollAnimation) revealFrame.numeralAlpha else 1f
    val numeralScale = if (showRollAnimation) revealFrame.numeralScale else 1f
    val quipAlpha = if (showRollAnimation) revealFrame.quipAlpha else 1f
    val detailAlpha = if (showRollAnimation) revealFrame.detailAlpha else 1f

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            if (showRollAnimation && dieAlpha > 0.01f) {
                DieGlyph(
                    face = rollFrame.face,
                    color = colors.primary,
                    modifier = Modifier
                        .size(160.dp)
                        .alpha(dieAlpha)
                        .scale(dieScale)
                        .rotate(rollFrame.rotationDeg),
                )
            }
            Text(
                text = roll.face.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 96.sp,
                    lineHeight = 96.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02).em,
                    fontFeatureSettings = "tnum",
                ),
                color = colors.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(numeralAlpha)
                    .scale(numeralScale)
                    .let { m ->
                        if (onRoll != null && !showRollAnimation) m.clickable(onClickLabel = rollLabel, onClick = onRoll) else m
                    }
                    .semantics {
                        contentDescription = numeralDesc
                        liveRegion = LiveRegionMode.Polite
                    },
            )
        }
        if (rolledAtMillis != null) {
            val context = LocalContext.current
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.label_rolled_at,
                    DateUtils.formatDateTime(
                        context,
                        rolledAtMillis,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                    ),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (originLabel != null) {
            // D-04: a watch roll says where it was rolled; own rolls and the ceremony pass null.
            Spacer(Modifier.height(4.dp))
            Text(
                text = originLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (quipText != null) {
            Spacer(Modifier.height(16.dp))
            PhoneQuipBubble(text = quipText, modifier = Modifier.alpha(quipAlpha))
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().alpha(detailAlpha), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Disabled while the details are still fading in (alpha does not block input);
            // same visual colors so the fade-in never flickers to a disabled look.
            OutlinedButton(
                onClick = onVerify,
                enabled = !showRollAnimation,
                border = BorderStroke(1.dp, colors.primary),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = colors.primary,
                    disabledContentColor = colors.primary,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.verify_cta))
            }
            if (verify != null) {
                VerifyStatusBlock(verify = verify)
            }
            Text(
                text = stringResource(R.string.reveal_details),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )
            Surface(color = colors.surfaceContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val hashLabel = stringResource(R.string.commitment_hash_heading)
                    val serverLabel = stringResource(R.string.label_server_seed)
                    val clientLabel = stringResource(R.string.label_client_seed)
                    val resultLabel = stringResource(R.string.label_result_hash)
                    val copyEnabled = !showRollAnimation
                    DetailField(hashLabel, roll.serverSeedHash, copyEnabled, onCopy = { onCopy(hashLabel, roll.serverSeedHash) })
                    DetailField(serverLabel, roll.serverSeed, copyEnabled, onCopy = { onCopy(serverLabel, roll.serverSeed) })
                    DetailField(clientLabel, roll.clientSeed, copyEnabled, onCopy = { onCopy(clientLabel, roll.clientSeed) })
                    DetailField(stringResource(R.string.label_nonce), roll.nonce.toString(), copyEnabled, onCopy = null)
                    DetailField(resultLabel, roll.hashHex, copyEnabled, onCopy = { onCopy(resultLabel, roll.hashHex) })
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DetailField(label: String, value: String, enabled: Boolean, onCopy: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (onCopy != null) {
            IconButton(onClick = onCopy, enabled = enabled) {
                Icon(
                    painter = painterResource(R.drawable.ic_content_copy),
                    contentDescription = stringResource(R.string.cd_copy, label),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Copies a post-reveal value with the platform clipboard. API 33+ shows the system confirmation;
 * API 30-32 gets the `copied` Snackbar. Values are public after the reveal, so no sensitive flag.
 */
@Composable
internal fun rememberCopyAction(snackbarHostState: SnackbarHostState): (String, String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copied = stringResource(R.string.copied)
    return remember(context, scope, copied, snackbarHostState) {
        { label, value ->
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, value))
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                scope.launch { snackbarHostState.showSnackbar(copied) }
            }
        }
    }
}

/** Speech bubble with its tail pointing up at the numeral; silent for TalkBack (folded into the numeral). */
@Composable
private fun PhoneQuipBubble(text: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val shape = remember(density) {
        GenericShape { size, _ ->
            val cornerRadius = with(density) { 12.dp.toPx() }
            val tailWidth = with(density) { 12.dp.toPx() }
            val tailHeight = with(density) { 8.dp.toPx() }
            val tailCenterX = size.width / 2f
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = tailHeight,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                ),
            )
            moveTo(tailCenterX - tailWidth / 2f, tailHeight)
            lineTo(tailCenterX, 0f)
            lineTo(tailCenterX + tailWidth / 2f, tailHeight)
            close()
        }
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * The die glyph drawn from the shared 108-unit grid (rounded square 30..78, rx10, stroke 4,
 * pips r5.5 from [DIE_FACE_PIPS]), same geometry as the Wear canvas and `splash_icon.xml`.
 */
@Composable
internal fun DieGlyph(face: Int, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val gridScale = size.width / 108f
        drawRoundRect(
            color = color,
            topLeft = Offset(30f * gridScale, 30f * gridScale),
            size = Size(48f * gridScale, 48f * gridScale),
            cornerRadius = CornerRadius(10f * gridScale, 10f * gridScale),
            style = Stroke(width = 4f * gridScale),
        )
        val pips = DIE_FACE_PIPS[face] ?: DIE_FACE_PIPS.getValue(6)
        pips.forEach { p ->
            drawCircle(
                color = color,
                radius = 5.5f * gridScale,
                center = Offset(p.x * gridScale, p.y * gridScale),
            )
        }
    }
}

/** Verify verdict as icon + text + color together, never color alone (VERIFY-02); one TalkBack utterance. */
@Composable
private fun VerifyStatusBlock(verify: VerifyStatus) {
    val colors = MaterialTheme.colorScheme
    val isValid = verify is VerifyStatus.Valid
    val statusColor = if (isValid) colors.tertiary else colors.error
    val hashOk = if (verify is VerifyStatus.Invalid) verify.hashOk else true
    val valueOk = if (verify is VerifyStatus.Invalid) verify.valueOk else true
    Column(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                painter = painterResource(if (isValid) R.drawable.ic_check else R.drawable.ic_close),
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = stringResource(if (isValid) R.string.verify_valid else R.string.verify_invalid),
                style = MaterialTheme.typography.titleMedium,
                color = statusColor,
            )
        }
        SubCheckLine(text = stringResource(R.string.verify_subcheck_hash), ok = hashOk)
        SubCheckLine(text = stringResource(R.string.verify_subcheck_value), ok = valueOk)
    }
}

@Composable
private fun SubCheckLine(text: String, ok: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            painter = painterResource(if (ok) R.drawable.ic_check else R.drawable.ic_close),
            contentDescription = null,
            tint = if (ok) colors.tertiary else colors.error,
            modifier = Modifier.size(20.dp),
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
    }
}
