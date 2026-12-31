package com.app.deadlyloudmouthdice.presentation.roll

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Height of the tail, included in the balloon's own height: the text needs this much extra top padding. */
val QUIP_TAIL_HEIGHT = 16.dp

/**
 * The comic balloon behind the phrase, shared by the watch and the phone: cream, inked outline, a hard
 * amber shadow and a small tilt, with the tail pointing up at the number that is "talking".
 * [frame] drives the entrance; the balloon grows from the tip of its tail.
 */
fun Modifier.quipBalloon(frame: RevealFrame): Modifier = this
    .graphicsLayer {
        alpha = frame.quipAlpha
        scaleX = frame.quipScale
        scaleY = frame.quipScale
        rotationZ = -2f
        transformOrigin = TransformOrigin(0.5f, 0f)
    }
    .drawBehind {
        val balloon = balloonPath(size, tail = QUIP_TAIL_HEIGHT.toPx(), unit = 1.dp.toPx())
        translate(3.dp.toPx(), 4.dp.toPx()) { drawPath(balloon, Color(Palette.AMBER)) }
        drawPath(balloon, Color(Palette.BALLOON))
        drawPath(balloon, Color(Palette.BALLOON_INK), style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    }

/** Draws the content [by] higher and gives that space back to what comes below. */
fun Modifier.pullUp(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height - by.roundToPx()) { placeable.place(0, -by.roundToPx()) }
}

private fun balloonPath(size: Size, tail: Float, unit: Float) = Path().apply {
    val w = size.width
    val h = size.height
    val r = minOf(24f * unit, (h - tail) / 2f, w / 4f)
    val cx = w / 2f
    moveTo(r, tail)
    lineTo(cx - 12f * unit, tail)
    quadraticTo(cx - 2f * unit, tail * 0.7f, cx + 4f * unit, 0f)
    quadraticTo(cx + 5f * unit, tail * 0.7f, cx + 12f * unit, tail)
    lineTo(w - r, tail)
    quadraticTo(w, tail, w, tail + r)
    lineTo(w, h - r)
    quadraticTo(w, h, w - r, h)
    lineTo(r, h)
    quadraticTo(0f, h, 0f, h - r)
    lineTo(0f, tail + r)
    quadraticTo(0f, tail, r, tail)
    close()
}
