package com.app.deadlyloudmouthdice.presentation.roll

import kotlin.math.PI
import kotlin.math.sin

// --- Die roll/reveal animation math, pip geometry and palette (UX-02, "Rolling Animation"
// handoff). Pure Kotlin shared by the Wear and phone ceremonies: no Android
// or Compose import, so the schedule is JVM-testable and both form factors draw the same
// frames. Moved byte-for-byte from the Wear CeremonyScreen.

/** A pip center on the die's 108-unit grid (outline bounds 30..78). */
data class Pip(val x: Float, val y: Float)

/** Pip centers per face, matching `splash_icon.xml`/the launcher icon. */
val DIE_FACE_PIPS: Map<Int, List<Pip>> = mapOf(
    1 to listOf(Pip(54f, 54f)),
    2 to listOf(Pip(42f, 42f), Pip(66f, 66f)),
    3 to listOf(Pip(42f, 42f), Pip(54f, 54f), Pip(66f, 66f)),
    4 to listOf(Pip(42f, 42f), Pip(66f, 42f), Pip(42f, 66f), Pip(66f, 66f)),
    5 to listOf(Pip(42f, 42f), Pip(66f, 42f), Pip(54f, 54f), Pip(42f, 66f), Pip(66f, 66f)),
    6 to listOf(
        Pip(42f, 42f), Pip(66f, 42f), Pip(42f, 54f),
        Pip(66f, 54f), Pip(42f, 66f), Pip(66f, 66f),
    ),
)

data class RollFrame(val face: Int, val rotationDeg: Float, val scale: Float)

/**
 * Rolling-die schedule: 8 face changes over 800ms at growing intervals (a
 * falling/losing-energy feel), wobble/scale easing out by the last segment. The
 * distractor faces (everything but the final two ticks) are the handoff's fixed
 * sequence — only the settle face is dynamic (the real roll result), so every roll
 * plays the same "fall" but always lands on the true value.
 *
 * Motion blur from the reference is deliberately dropped: `Modifier.blur` needs API
 * 31+ (`RenderEffect`) and silently no-ops on this app's API-30 floor, and a 1.2px
 * blur on a tumbling ~2cm watch glyph is low value for the API-guard/complexity cost.
 */
fun rollFrameAt(progress: Float, finalFace: Int): RollFrame {
    data class Seg(val t: Float, val face: Int)
    val schedule = listOf(
        Seg(0.00f, 2), Seg(0.09f, 5), Seg(0.18f, 1), Seg(0.28f, 6),
        Seg(0.39f, 3), Seg(0.52f, 2), Seg(0.66f, 6),
        Seg(0.81f, finalFace), Seg(1.00f, finalFace),
    )
    var seg = schedule.first()
    var idx = 0
    schedule.forEachIndexed { i, s -> if (progress >= s.t) { seg = s; idx = i } }
    val next = schedule.getOrElse(idx + 1) { seg }
    val segProgress = if (next.t > seg.t) {
        ((progress - seg.t) / (next.t - seg.t)).coerceIn(0f, 1f)
    } else {
        1f
    }
    // At progress >= 1 the die MUST render perfectly settled (rotation 0, scale 1) —
    // this is the exact frame the Reveal haptic fires on (see the caller).
    if (progress >= 1f) return RollFrame(seg.face, rotationDeg = 0f, scale = 1f)
    val settling = progress > 0.81f
    val wobble = if (settling) (1f - (progress - 0.81f) / 0.19f).coerceIn(0f, 1f) else 1f
    val rotate = (if (segProgress < 0.5f) -10f else 10f) * wobble
    val scale = (1f + sin(segProgress * PI.toFloat()) * 0.08f) *
        (if (settling) (0.92f + 0.08f * (1f - wobble)) else 1f)
    return RollFrame(seg.face, rotationDeg = rotate, scale = scale)
}

data class RevealFrame(
    val dieAlpha: Float,
    val dieScale: Float,
    val numeralAlpha: Float,
    val numeralScale: Float,
    val quipAlpha: Float,
    val quipScale: Float,
    val detailAlpha: Float,
)

/**
 * Reveal cross-fade: the settled die grows-while-fading-out (feels like it's
 * "opening") as the numeral grows-in, then the quip pops in (a little too big, then its
 * own size) and the seed/verify detail block follows — ~700ms total, driven by one 0->1 progress value.
 */
fun revealFrameAt(progress: Float): RevealFrame {
    val dieAlpha = (1f - progress / 0.32f).coerceIn(0f, 1f)
    val dieScale = 1f + progress * 0.9f
    val numeralAlpha = ((progress - 0.14f) / 0.28f).coerceIn(0f, 1f)
    val numeralScale = 0.6f + numeralAlpha * 0.4f
    val quipAlpha = ((progress - 0.48f) / 0.18f).coerceIn(0f, 1f)
    val pop = ((progress - 0.48f) / 0.34f).coerceIn(0f, 1f)
    val quipScale = if (pop < 0.6f) 0.5f + pop / 0.6f * 0.62f else 1f + (1f - pop) / 0.4f * 0.12f
    val detailAlpha = ((progress - 0.62f) / 0.20f).coerceIn(0f, 1f)
    return RevealFrame(dieAlpha, dieScale, numeralAlpha, numeralScale, quipAlpha, quipScale, detailAlpha)
}

/** Hex tokens shared by the Wear and phone themes, opaque ARGB. */
object Palette {
    const val AMBER = 0xFFFFD740
    const val SUCCESS_GREEN = 0xFF6DD58C
    const val ERROR_RED = 0xFFFFB4AB
    const val BACKGROUND = 0xFF000000
    const val SURFACE = 0xFF1C1B1F
    const val SURFACE_HIGH = 0xFF2A292E
    const val ON_SURFACE = 0xFFE6E1E5
    const val ON_SURFACE_VARIANT = 0xFFC9C5CA
    const val OUTLINE = 0xFF49474E
    const val OUTLINE_VARIANT = 0xFF333238
    const val BALLOON = 0xFFFFF6D6
    const val BALLOON_INK = 0xFF141216
}
