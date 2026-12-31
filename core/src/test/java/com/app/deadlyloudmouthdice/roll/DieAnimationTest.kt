package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.presentation.roll.DIE_FACE_PIPS
import com.app.deadlyloudmouthdice.presentation.roll.RevealFrame
import com.app.deadlyloudmouthdice.presentation.roll.RollFrame
import com.app.deadlyloudmouthdice.presentation.roll.revealFrameAt
import com.app.deadlyloudmouthdice.presentation.roll.rollFrameAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-06 JVM half: the shared roll/reveal frame schedule and pip table. The final frame is
 * perfectly settled (rotation 0, scale 1). Motion blur has no field (dropped for the API 30
 * floor), so the "blur 0" clause holds by construction. Characterization samples are
 * hand-computed from the Wear formula and pin the moved math.
 */
class DieAnimationTest {

    private val tol = 1e-4f

    private fun assertRoll(expected: RollFrame, actual: RollFrame) {
        assertEquals("face", expected.face, actual.face)
        assertEquals("rotation", expected.rotationDeg, actual.rotationDeg, tol)
        assertEquals("scale", expected.scale, actual.scale, tol)
    }

    private fun assertReveal(expected: RevealFrame, actual: RevealFrame) {
        assertEquals("dieAlpha", expected.dieAlpha, actual.dieAlpha, tol)
        assertEquals("dieScale", expected.dieScale, actual.dieScale, tol)
        assertEquals("numeralAlpha", expected.numeralAlpha, actual.numeralAlpha, tol)
        assertEquals("numeralScale", expected.numeralScale, actual.numeralScale, tol)
        assertEquals("quipAlpha", expected.quipAlpha, actual.quipAlpha, tol)
        assertEquals("quipScale", expected.quipScale, actual.quipScale, tol)
        assertEquals("detailAlpha", expected.detailAlpha, actual.detailAlpha, tol)
    }

    @Test
    fun rollFinalFrame_isSettledOnTheRealFace() {
        for (f in 1..6) assertRoll(RollFrame(f, 0f, 1f), rollFrameAt(1f, f))
    }

    @Test
    fun revealFinalFrame_showsNumeralQuipAndDetail() {
        assertReveal(RevealFrame(0f, 1.9f, 1f, 1f, 1f, 1f, 1f), revealFrameAt(1f))
    }

    @Test
    fun revealFirstFrame_showsOnlyTheDie() {
        assertReveal(RevealFrame(1f, 1f, 0f, 0.6f, 0f, 0.5f, 0f), revealFrameAt(0f))
    }

    @Test
    fun pips_countEqualsFace_andStayInsideTheOutline() {
        for (f in 1..6) {
            val pips = DIE_FACE_PIPS.getValue(f)
            assertEquals(f, pips.size)
            pips.forEach { assertTrue("pip $it of face $f", it.x in 30f..78f && it.y in 30f..78f) }
        }
    }

    @Test
    fun rollFrame_characterizationSamples() {
        assertRoll(RollFrame(5, -10f, 1.02736f), rollFrameAt(0.10f, 4))
        assertRoll(RollFrame(3, 10f, 1.03718f), rollFrameAt(0.5f, 4))
        assertRoll(RollFrame(4, -5.26316f, 1.03426f), rollFrameAt(0.9f, 4))
    }

    @Test
    fun revealFrame_characterizationSample() {
        assertReveal(RevealFrame(0f, 1.45f, 1f, 1f, 0.11111f, 0.56078f, 0f), revealFrameAt(0.5f))
    }

    @Test
    fun quip_overshootsBeforeItSettles() {
        assertEquals(1.12f, revealFrameAt(0.684f).quipScale, 1e-3f)
    }
}
