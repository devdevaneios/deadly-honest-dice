package com.app.deadlyloudmouthdice.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.app.deadlyloudmouthdice.core.R
import com.app.deadlyloudmouthdice.utils.VerifyExample

/**
 * Provably Fair Help (PHONE-04): the watch's analogy + byte-exact recipe, worked example from
 * [VerifyExample] (never retyped). No top-bar title on purpose: `help_title` would ellipsize.
 * The third section ("Offline and sync", D-13) is static text disclosing that each device works
 * offline and how Google Play services carries the shared history; no sync state, no links.
 * The fourth and last one is the in-app privacy text, which points to the Play page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneHelpScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.help_dismiss),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                val typography = MaterialTheme.typography
                Text(stringResource(R.string.help_title), style = typography.titleLarge)
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.help_analogy_heading), Modifier.semantics { heading() }, style = typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.help_analogy_body), style = typography.bodyLarge)
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.help_recipe_heading), Modifier.semantics { heading() }, style = typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.help_recipe_intro), style = typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.help_recipe_warning), style = typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.help_recipe_step1), style = typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                ValueFields(
                    stringResource(R.string.label_server_seed) to VerifyExample.SERVER_SEED,
                    stringResource(R.string.help_label_hash_server_seed) to VerifyExample.SERVER_SEED_HASH,
                )
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.help_recipe_step2), style = typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                ValueFields(
                    stringResource(R.string.label_client_seed) to VerifyExample.CLIENT_SEED,
                    stringResource(R.string.label_nonce) to VerifyExample.NONCE.toString(),
                    stringResource(R.string.help_label_hash_result) to VerifyExample.ROLL_HASH,
                )
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.help_recipe_step3), style = typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                ValueFields(stringResource(R.string.label_face) to VerifyExample.FACE.toString())
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.help_sync_heading), Modifier.semantics { heading() }, style = typography.titleMedium)
                listOf(
                    R.string.help_sync_offline,
                    R.string.help_sync_transport,
                    R.string.help_sync_trust,
                    R.string.help_sync_payload,
                    R.string.help_sync_off,
                ).forEach {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(it), style = typography.bodyLarge)
                }
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.help_privacy_heading), Modifier.semantics { heading() }, style = typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.help_privacy_body), style = typography.bodyLarge)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ValueFields(vararg fields: Pair<String, String>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fields.forEach { (label, value) ->
            Column {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
