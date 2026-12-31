package com.app.deadlyloudmouthdice.presentation.roll

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.app.deadlyloudmouthdice.presentation.theme.DeadlyLoudmouthDiceTheme

/**
 * Minimal comic speech bubble (QUIP-01, UI-SPEC Quip Bubble Contract) rendering an
 * ALREADY-RESOLVED [text] — never a raw hashHex, never performs its own lookup, so this
 * Composable itself cannot fail (the entire failure surface lives inside [selectQuip]).
 *
 * A11y-silent by design (UI-SPEC Anti-Pattern): [text] is NEVER independently announced
 * by TalkBack via [Modifier.clearAndSetSemantics] — its content is already folded into
 * the revealed numeral's single merged `contentDescription` built at the 04-05 call
 * site. This composable does not rely on cross-composable `mergeDescendants`.
 */
@Composable
fun QuipBubble(text: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val bubbleShape = remember(density) { bubbleShape(density) }
    Box(
        modifier = modifier
            .clip(bubbleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), // top: 8dp tail + 8dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * A 12dp-corner-radius rounded rect with a 12dp wide x 8dp tall triangular tail
 * centered on the TOP edge (UI-SPEC Quip Bubble Contract: "tail centered on the edge
 * nearest the numeral" — the bubble sits below the numeral in RevealedContent, so the
 * tail points up toward it, not down away from it). [GenericShape]'s builder lambda has
 * no [Density] receiver, so the dp->px conversion is done up front via the
 * caller-supplied [density] and closed over.
 */
private fun bubbleShape(density: Density): Shape = GenericShape { size, _ ->
    val cornerRadius = with(density) { 12.dp.toPx() }
    val tailWidth = with(density) { 12.dp.toPx() }
    val tailHeight = with(density) { 8.dp.toPx() }
    val bodyTop = tailHeight
    val tailCenterX = size.width / 2f

    addRoundRect(
        RoundRect(
            left = 0f,
            top = bodyTop,
            right = size.width,
            bottom = size.height,
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
        ),
    )
    moveTo(tailCenterX - tailWidth / 2f, bodyTop)
    lineTo(tailCenterX, bodyTop - tailHeight)
    lineTo(tailCenterX + tailWidth / 2f, bodyTop)
    close()
}

private val SAMPLE_QUIP = "Rolling with confidence!"

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun QuipBubblePreview() {
    DeadlyLoudmouthDiceTheme {
        QuipBubble(text = SAMPLE_QUIP)
    }
}
