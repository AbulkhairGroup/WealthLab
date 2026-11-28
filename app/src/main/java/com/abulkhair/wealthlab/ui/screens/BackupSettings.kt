package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.BuildConfig
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.s

/**
 * M28 — the optional Drive flavor's settings surface.
 *
 * In the default (FOSS) build [BuildConfig.DRIVE_ENABLED] is false, so this screen explains that the
 * flavor is not present instead of showing dead switches. In the `drive` flavor it shows the four
 * disclosures M28 requires BEFORE anything can be enabled:
 *  1. the developer's OAuth client-ID setup,
 *  2. exactly which permission is requested and why (hidden appDataFolder only),
 *  3. that syncing uploads the *encrypted* backup to Google's servers,
 *  4. that a forgotten passphrase means the synced backup is unrecoverable.
 *
 * The app still works fully without it: no login is ever required.
 */
@Composable
fun DriveSyncScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var acknowledged by remember { mutableStateOf(false) }

    SubScreen("drive_sync", nav) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!BuildConfig.DRIVE_ENABLED) {
                WlCard {
                    Text(s("drive_not_in_build"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    LegalText(s("drive_not_in_build_sub"))
                }
                // the disclosures are still readable, because the build may be enabled later
                WlCard {
                    SectionHeader(s("drive_what_it_does"))
                    listOf(
                        "drive_setup_client_id",
                        "drive_scope_appdata",
                        "drive_ciphertext_only",
                        "drive_passphrase_loss"
                    ).forEach { key ->
                        Row {
                            Text("• ", style = MaterialTheme.typography.bodySmall)
                            Text(s(key), style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            } else {
                WlCard {
                    SectionHeader(s("drive_what_it_does"))
                    listOf(
                        "drive_setup_client_id",
                        "drive_scope_appdata",
                        "drive_ciphertext_only",
                        "drive_passphrase_loss"
                    ).forEach { key ->
                        Row {
                            Text("• ", style = MaterialTheme.typography.bodySmall)
                            Text(s(key), style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                ToggleRow(s("drive_i_understand"), null, acknowledged) { acknowledged = it }
                SecondaryButton(
                    s("drive_connect"),
                    onClick = { vm.connectDrive() },
                    modifier = Modifier.fillMaxWidth()
                )
                if (!acknowledged) {
                    LegalText(s("drive_ack_required"))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
