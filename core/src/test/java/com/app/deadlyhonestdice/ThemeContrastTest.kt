package com.app.deadlyhonestdice

import com.app.deadlyhonestdice.presentation.roll.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * UX-02 boundary: proves `HighlightAmber` (#FFD740) clears the >=4.5:1 WCAG contrast
 * threshold against both dark backgrounds it is used over, and that it is hex-distinct
 * from the existing verify-status colors (SuccessGreen / error) — a future edit cannot
 * accidentally collapse the numeral accent into the valid/invalid verdict color.
 *
 * Pure Kotlin, no Android imports — the hex triplets are parsed as plain [Int]s so this
 * test runs on the JVM unit-test classpath without a Robolectric/instrumented dependency.
 */
class ThemeContrastTest {

    // ---- WCAG relative-luminance / contrast-ratio helpers (standard sRGB formula) ----

    private fun srgbChannelToLinear(c: Int): Double {
        val cs = c / 255.0
        return if (cs <= 0.03928) cs / 12.92 else Math.pow((cs + 0.055) / 1.055, 2.4)
    }

    private fun relativeLuminance(r: Int, g: Int, b: Int): Double {
        val rl = srgbChannelToLinear(r)
        val gl = srgbChannelToLinear(g)
        val bl = srgbChannelToLinear(b)
        return 0.2126 * rl + 0.7152 * gl + 0.0722 * bl
    }

    private fun relativeLuminance(hex: Int): Double {
        val r = (hex shr 16) and 0xFF
        val g = (hex shr 8) and 0xFF
        val b = hex and 0xFF
        return relativeLuminance(r, g, b)
    }

    private fun contrastRatio(l1: Double, l2: Double): Double {
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun contrastRatio(hexA: Int, hexB: Int): Double =
        contrastRatio(relativeLuminance(hexA), relativeLuminance(hexB))

    // ---- Hex constants (literal, matching UI-SPEC's Color table) ----

    private val highlightAmber = 0xFFD740
    private val background = 0x000000
    private val surfaceContainer = 0x1C1B1F
    private val successGreen = 0x6DD58C
    private val errorRed = 0xFFB4AB

    // Test 1: HighlightAmber vs OLED-black background clears >=4.5:1.
    @Test
    fun highlightAmber_onBlackBackground_clearsWcagAAContrast() {
        val ratio = contrastRatio(highlightAmber, background)
        assertTrue("expected >=4.5:1 on #000000, was $ratio", ratio >= 4.5)
    }

    // Test 2: HighlightAmber vs surfaceContainer clears >=4.5:1.
    @Test
    fun highlightAmber_onSurfaceContainer_clearsWcagAAContrast() {
        val ratio = contrastRatio(highlightAmber, surfaceContainer)
        assertTrue("expected >=4.5:1 on #1C1B1F, was $ratio", ratio >= 4.5)
    }

    // Test 3: HighlightAmber is hex-distinct from SuccessGreen and error (regression lock).
    @Test
    fun highlightAmber_isHexDistinctFromVerifyStatusColors() {
        assertNotEquals("HighlightAmber must not equal SuccessGreen", successGreen, highlightAmber)
        assertNotEquals("HighlightAmber must not equal error red", errorRed, highlightAmber)
    }

    // ---- Phase 7 (D-07): the shared :core Palette backs both themes ----

    private fun rgb(value: Long): Int = (value and 0xFFFFFFL).toInt()

    // Test 4: Palette hex tokens equal the UI-SPEC literals above.
    @Test
    fun palette_matchesUiSpecLiterals() {
        assertEquals(highlightAmber, rgb(Palette.AMBER))
        assertEquals(background, rgb(Palette.BACKGROUND))
        assertEquals(surfaceContainer, rgb(Palette.SURFACE))
        assertEquals(successGreen, rgb(Palette.SUCCESS_GREEN))
        assertEquals(errorRed, rgb(Palette.ERROR_RED))
    }

    // Test 5: every phone color-scheme text/background pair clears >=4.5:1.
    @Test
    fun phoneScheme_pairs_clearWcagAA() {
        val pairs = listOf(
            "amber on background" to (Palette.AMBER to Palette.BACKGROUND),
            "amber on surface" to (Palette.AMBER to Palette.SURFACE),
            "onPrimary on amber" to (Palette.SURFACE to Palette.AMBER),
            "onSurface on surface" to (Palette.ON_SURFACE to Palette.SURFACE),
            "inverse snackbar: surface on onSurface" to (Palette.SURFACE to Palette.ON_SURFACE),
            "onSurfaceVariant on background" to (Palette.ON_SURFACE_VARIANT to Palette.BACKGROUND),
            "onSurfaceVariant on surface" to (Palette.ON_SURFACE_VARIANT to Palette.SURFACE),
            "success on background" to (Palette.SUCCESS_GREEN to Palette.BACKGROUND),
            "success on surface" to (Palette.SUCCESS_GREEN to Palette.SURFACE),
            "error on background" to (Palette.ERROR_RED to Palette.BACKGROUND),
            "error on surface" to (Palette.ERROR_RED to Palette.SURFACE),
        )
        pairs.forEach { (name, pair) ->
            val ratio = contrastRatio(rgb(pair.first), rgb(pair.second))
            assertTrue("$name expected >=4.5:1, was $ratio", ratio >= 4.5)
        }
    }

    // Phase 8: switch track/thumb and origin icon pairs
    @Test
    fun syncSwitchAndOriginIcon_pairs_clearNonTextContrast() {
        val pairs = listOf(
            "checked track amber vs surface" to (Palette.AMBER to Palette.SURFACE),
            "thumb surface on amber" to (Palette.SURFACE to Palette.AMBER),
            "unchecked onSurfaceVariant vs surface" to (Palette.ON_SURFACE_VARIANT to Palette.SURFACE),
            "origin icon onSurfaceVariant on background" to (Palette.ON_SURFACE_VARIANT to Palette.BACKGROUND),
        )
        pairs.forEach { (name, pair) ->
            val ratio = contrastRatio(rgb(pair.first), rgb(pair.second))
            assertTrue("$name expected >=3:1, was $ratio", ratio >= 3.0)
        }
    }
}
