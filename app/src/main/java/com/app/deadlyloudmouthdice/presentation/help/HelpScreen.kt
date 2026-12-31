package com.app.deadlyloudmouthdice.presentation.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.app.deadlyloudmouthdice.core.R
import com.app.deadlyloudmouthdice.presentation.theme.DeadlyLoudmouthDiceTheme
import com.app.deadlyloudmouthdice.utils.VerifyExample

/**
 * The Help screen (UX-06): a plain-language "what is provably-fair" analogy
 * plus a numbered, byte-exact "verify it yourself" recipe (VERIFY-03).
 *
 * The worked example is golden vector #1 — the SAME [VerifyExample] constants
 * `HelpContentTest` regression-locks against `HashUtils`/`NumberUtils` — never
 * re-typed hex/numeric literals in this file or in `strings.xml`. 100%
 * offline: no outbound links anywhere (REL-01).
 * The third section discloses how Google Play services carries the sync (D-13); the fourth and
 * last one is the in-app privacy text, which points to the Play page and holds no address.
 *
 * Uses the SAME `ScreenScaffold` + `TransformingLazyColumn` scroll pattern as
 * `CeremonyScreen` (Phase 2 precedent) so long analogy/recipe prose and
 * monospace hash lines scroll rather than clip.
 */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    AppScaffold {
        ScreenScaffold(
            scrollState = listState,
            edgeButton = {
                EdgeButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.help_dismiss),
                    )
                }
            },
        ) { contentPadding ->
            TransformingLazyColumn(contentPadding = contentPadding, state = listState) {
                item {
                    Text(
                        // Bold distinguishes the page title from the titleMedium
                        // section headings below it, which otherwise read at identical
                        // weight — same type role, no new size/typeface introduced.
                        text = stringResource(R.string.help_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        // Centred and inset: at rest the round bezel cut the first letters.
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, end = 8.dp),
                    )
                }

                // Part 1: plain-language analogy.
                item {
                    Text(
                        text = stringResource(R.string.help_analogy_heading),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).semantics { heading() },
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.help_analogy_body),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Part 2: numbered external-verification recipe.
                item {
                    Text(
                        text = stringResource(R.string.help_recipe_heading),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).semantics { heading() },
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.help_recipe_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.help_recipe_warning),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Step 1: commitment — serverSeed hashed alone.
                item {
                    Text(
                        text = stringResource(R.string.help_recipe_step1),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    ValueField(
                        label = stringResource(R.string.label_server_seed),
                        value = VerifyExample.SERVER_SEED,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    ValueField(
                        label = stringResource(R.string.help_label_hash_server_seed),
                        value = VerifyExample.SERVER_SEED_HASH,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Step 2: result hash — serverSeed + clientSeed + nonce, no delimiter.
                item {
                    Text(
                        text = stringResource(R.string.help_recipe_step2),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                item {
                    ValueField(
                        label = stringResource(R.string.label_client_seed),
                        value = VerifyExample.CLIENT_SEED,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    ValueField(
                        label = stringResource(R.string.label_nonce),
                        value = VerifyExample.NONCE.toString(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    ValueField(
                        label = stringResource(R.string.help_label_hash_result),
                        value = VerifyExample.ROLL_HASH,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Step 3: face = (first 8 hex chars as int) mod 6, plus 1.
                item {
                    Text(
                        text = stringResource(R.string.help_recipe_step3),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                item {
                    ValueField(
                        label = stringResource(R.string.label_face),
                        value = VerifyExample.FACE.toString(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Part 3 (D-13): offline + sync transport disclosure, static for every user.
                item {
                    Text(
                        text = stringResource(R.string.help_sync_heading),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).semantics { heading() },
                    )
                }
                listOf(
                    R.string.help_sync_offline,
                    R.string.help_sync_transport,
                    R.string.help_sync_trust,
                    R.string.help_sync_payload,
                    R.string.help_sync_off,
                ).forEach { body ->
                    item {
                        Text(
                            text = stringResource(body),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Part 4: in-app privacy text.
                item {
                    Text(
                        text = stringResource(R.string.help_privacy_heading),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).semantics { heading() },
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.help_privacy_body),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * One recipe field: a body label above its full monospace hex/numeric value
 * (wrapping, never truncated) — mirrors `CeremonyScreen`'s private `SeedField`
 * shape locally, since that composable cannot be imported across files.
 */
@Composable
private fun ValueField(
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

@WearPreviewDevices
@WearPreviewFontScales
@Composable
@Preview
private fun HelpScreenPreview() {
    DeadlyLoudmouthDiceTheme {
        HelpScreen(onBack = {})
    }
}
