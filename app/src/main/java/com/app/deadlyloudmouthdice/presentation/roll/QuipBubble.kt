package com.app.deadlyloudmouthdice.presentation.roll

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.app.deadlyloudmouthdice.presentation.theme.DeadlyLoudmouthDiceTheme

/**
 * What the number says, in the comic balloon shared with the phone ([quipBalloon]). Renders an
 * ALREADY-RESOLVED [text] and never looks one up, so it cannot fail ([selectQuip] can).
 *
 * Silent for TalkBack: the text is already in the numeral's merged `contentDescription`.
 */
@Composable
fun QuipBubble(text: String, frame: RevealFrame, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            lineBreak = LineBreak.Heading,
            // With large text on a small watch only a very long word is wider than the balloon. The others wrap whole.
            hyphens = if (text.split(' ', '\n').any { it.length > 14 }) Hyphens.Auto else Hyphens.None,
        ),
        color = Color(Palette.BALLOON_INK),
        textAlign = TextAlign.Center,
        modifier = modifier
            .quipBalloon(frame)
            .padding(start = 10.dp, end = 10.dp, top = QUIP_TAIL_HEIGHT + 8.dp, bottom = 8.dp)
            .clearAndSetSemantics {},
    )
}

private val SAMPLE_QUIP = "Nem bom, nem ruim.\nIgual a você hoje."

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun QuipBubblePreview() {
    DeadlyLoudmouthDiceTheme {
        QuipBubble(text = SAMPLE_QUIP, frame = revealFrameAt(1f))
    }
}
