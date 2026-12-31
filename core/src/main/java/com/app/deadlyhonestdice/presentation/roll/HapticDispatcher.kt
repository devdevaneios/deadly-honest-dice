package com.app.deadlyhonestdice.presentation.roll

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * The 4 distinct ceremony haptic moments (UX-03). Exactly Roll / Reveal / Valid /
 * Invalid — no more, no fewer; each maps to its own perceptibly-distinct feel in
 * [HapticDispatcher.fire].
 */
sealed interface HapticEvent {
    data object Roll : HapticEvent
    data object Reveal : HapticEvent
    data object Valid : HapticEvent
    data object Invalid : HapticEvent
}

/**
 * Two-tier, graceful-degrade haptic wrapper — structural
 * analog of [MotionEntropySource]'s "no sensor -> no-op, never crash" idiom, applied
 * here as "no vibrator -> no-op, never crash".
 *
 * **Tier 1 (primary):** named [VibrationEffect] constants/factories — 4 distinct
 * platform feels for the 4 [HapticEvent]s. `Roll`/`Reveal`/`Valid` are gated on
 * [Vibrator.areEffectsSupported] (API 30, this project's minSdk floor); `Invalid`'s
 * timed [VibrationEffect.createWaveform] is honored by any vibrator with no
 * hardware-support ambiguity, so it needs no fallback tier.
 *
 * **Tier 2 (fallback):** when a predefined effect reports NO or UNKNOWN support,
 * dispatch is routed through the caller-supplied Compose [haptics]
 * ([androidx.compose.ui.hapticfeedback.HapticFeedback], sourced from
 * `LocalHapticFeedback.current` at the 04-05 call site) instead of silently
 * dropping the event. `androidx.compose.ui:ui`'s built-in [HapticFeedbackType] set
 * is effectively limited to the `LongPress`/`TextHandleMove` family,
 * so this tier intentionally does not preserve 4-way distinctness — it only
 * guarantees SOME feedback instead of silence.
 *
 * **Watch:** `Reveal` and `Valid` are timed effects. The predefined ones last about 30 ms on the
 * Galaxy Watch7 and were not felt on the wrist (0 of 3); 80 ms was (3 of 3).
 *
 * **API 30/31 acquisition split:** on API 31+
 * (`Build.VERSION_CODES.S`), the [Vibrator] is obtained via [VibratorManager]
 * (`Context.VIBRATOR_MANAGER_SERVICE`); on API 30 (this project's minSdk floor),
 * the deprecated-but-functional direct `Context.VIBRATOR_SERVICE` cast is used.
 */
class HapticDispatcher(
    private val context: Context,
    private val haptics: HapticFeedback,
) {
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val isWatch by lazy { context.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH) }

    fun fire(event: HapticEvent) {
        val v = vibrator ?: return // graceful degrade — no vibrator subsystem present at all.
        if (!v.hasVibrator()) return // graceful degrade — no vibrator hardware at all.

        when (event) {
            HapticEvent.Roll -> firePredefinedOrFallback(v, VibrationEffect.EFFECT_TICK) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            HapticEvent.Reveal ->
                if (isWatch) {
                    v.vibrate(VibrationEffect.createOneShot(80, 200))
                } else {
                    firePredefinedOrFallback(v, VibrationEffect.EFFECT_HEAVY_CLICK) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
            HapticEvent.Valid ->
                if (isWatch) {
                    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 80, 100, 80), intArrayOf(0, 200, 0, 200), -1))
                } else {
                    firePredefinedOrFallback(v, VibrationEffect.EFFECT_DOUBLE_CLICK) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
            HapticEvent.Invalid ->
                // Timed on/off waveform — honored by any vibrator, no support ambiguity,
                // so this event needs no fallback tier.
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400), -1))
        }
    }

    /**
     * Shared Tier 1/Tier 2 gate for the 3 predefined-effect events (Roll/Reveal/Valid):
     * [Vibrator.areEffectsSupported] is checked; a YES result dispatches the named
     * [VibrationEffect] (Tier 1 primary), any other result (NO or UNKNOWN — treated as
     * unsupported) invokes [fallback] instead (Tier 2).
     */
    private fun firePredefinedOrFallback(vibrator: Vibrator, effectId: Int, fallback: () -> Unit) {
        val supported = vibrator.areEffectsSupported(effectId)[0]
        if (supported == Vibrator.VIBRATION_EFFECT_SUPPORT_YES) {
            vibrator.vibrate(VibrationEffect.createPredefined(effectId))
        } else {
            fallback()
        }
    }
}
