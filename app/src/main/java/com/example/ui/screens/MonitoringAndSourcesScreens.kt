package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.HolmesSetupConfig
import com.example.data.local.SetupPreferences
import com.example.ui.components.ProviderHealthStrip
import com.example.ui.theme.CyberAlertRed
import com.example.ui.theme.NeonMint
import com.example.ui.viewmodel.PrivacyHubViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MonitoringScreen(
    setupPreferences: SetupPreferences,
    setupConfig: HolmesSetupConfig,
    privacyHubViewModel: PrivacyHubViewModel,
    onShowMessage: (String) -> Unit,
    onDeleteAllUserData: () -> Unit,
) {
    val context = LocalContext.current
    val uiState by privacyHubViewModel.uiState.collectAsStateWithLifecycle()

    var monitoringEnabled by remember(setupConfig.monitoringEnabled) { mutableStateOf(setupConfig.monitoringEnabled) }
    var email by remember(setupConfig.monitoringEmail) { mutableStateOf(setupConfig.monitoringEmail) }
    var domain by remember(setupConfig.monitoringDomain) { mutableStateOf(setupConfig.monitoringDomain) }
    var repo by remember(setupConfig.monitoringRepo) { mutableStateOf(setupConfig.monitoringRepo) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Delete All My Data?") },
            text = {
                Text("This permanently erases encrypted DataStore credentials, saved Searches, local audit logs, caches, and any synced cloud casebook entries for your signed-in account.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeConfirm = false
                        onDeleteAllUserData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberAlertRed),
                ) {
                    Text("Delete Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Monitoring Center", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Switch(
                                checked = monitoringEnabled,
                                onCheckedChange = {
                                    monitoringEnabled = it
                                    setupPreferences.saveMonitoringConfig(it, 7, email, domain, repo)
                                },
                            )
                        }
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Monitored Email (Requires HIBP Key)") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = domain,
                            onValueChange = { domain = it },
                            label = { Text("Monitored Domain (e.g., mydomain.org)") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = repo,
                            onValueChange = { repo = it },
                            label = { Text("Monitored GitHub Repo (owner/repo)") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    setupPreferences.saveMonitoringConfig(monitoringEnabled, 7, email, domain, repo)
                                    onShowMessage("Saved monitoring targets securely.")
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text("Save Targets")
                            }
                            Button(
                                onClick = {
                                    setupPreferences.saveMonitoringConfig(monitoringEnabled, 7, email, domain, repo)
                                    privacyHubViewModel.runScheduledMonitorNow(context, onShowMessage)
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("run_monitor_now_button"),
                            ) {
                                Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Run Check Now")
                            }
                        }
                        if (setupConfig.lastMonitoringRunMillis > 0L) {
                            val formatted = remember(setupConfig.lastMonitoringRunMillis) {
                                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(setupConfig.lastMonitoringRunMillis))
                            }
                            Text(
                                text = "Last check completed: $formatted",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonMint,
                            )
                        }
                    }
                }

                // Audit Log
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Sanitized Audit Log (${uiState.auditEvents.size})", style = MaterialTheme.typography.titleMedium)
                            }
                            if (uiState.auditEvents.isNotEmpty()) {
                                TextButton(onClick = { privacyHubViewModel.clearLocalAuditLog() }) {
                                    Text("Clear")
                                }
                            }
                        }
                        if (uiState.auditEvents.isEmpty()) {
                            Text(
                                text = "No provider checks logged yet. Raw API keys and sensitive inputs are never recorded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }
                            uiState.auditEvents.take(15).forEach { ev ->
                                Text(
                                    text = "${fmt.format(Date(ev.timestampMillis))} • ${ev.action} (${ev.provider}) -> ${ev.outcome}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Full Data Deletion Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = CyberAlertRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, CyberAlertRed.copy(alpha = 0.45f)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Privacy Control • Delete All Stored Data",
                            style = MaterialTheme.typography.titleMedium,
                            color = CyberAlertRed,
                        )
                        Text(
                            text = "Removes local Keystore-encrypted credentials, search history, audit log, image caches, and user-owned cloud records.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { showWipeConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberAlertRed),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("delete_all_data_button"),
                        ) {
                            Icon(imageVector = Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete All My Data", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SourceManagerScreen(
    setupPreferences: SetupPreferences,
    setupConfig: HolmesSetupConfig,
    privacyHubViewModel: PrivacyHubViewModel,
    onOpenSetup: () -> Unit,
) {
    val uiState by privacyHubViewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Consent & Provider Configuration", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("External Provider Lookups", style = MaterialTheme.typography.titleSmall)
                                Text("Allow requests to HIBP, DNS, crt.sh, NVD, GitHub & OSINT endpoints.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = setupConfig.externalSearchConsent,
                                onCheckedChange = { setupPreferences.updateConsent(it, setupConfig.aiSynthesisConsent) },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Gemini AI Synthesis & Photo Vision", style = MaterialTheme.typography.titleSmall)
                                Text("Send retrieved evidence summaries to Gemini when synthesizing dossiers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = setupConfig.aiSynthesisConsent,
                                onCheckedChange = { setupPreferences.updateConsent(setupConfig.externalSearchConsent, it) },
                            )
                        }

                        Text(
                            text = "Credential Status (Encrypted in Keystore DataStore):",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "• Gemini API Key: ${if (setupConfig.geminiApiKey.isNotBlank()) "Configured (masked)" else "Not set"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "• HIBP API Key: ${if (setupConfig.hibpApiKey.isNotBlank()) "Configured (masked)" else "Not set (public catalogue & k-Anonymity still active)"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "• GitHub Token: ${if (setupConfig.githubToken.isNotBlank()) "Configured (masked)" else "Not set (public API only)"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(
                            onClick = onOpenSetup,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Icon(imageVector = Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Update Keys in Setup Screen")
                        }
                    }
                }

                if (uiState.allProviderHealth.isNotEmpty()) {
                    ProviderHealthStrip(uiState.allProviderHealth)
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = "Keyless adapters active: Wikipedia, Wikimedia Commons, Reddit, Bluesky, Mastodon, Hacker News, StackOverflow, GitHub Public API, arXiv, OpenAlex, Internet Archive, NIST NVD CVE, Google DoH DNS, crt.sh, Pwned Passwords (k-Anonymity) & DuckDuckGo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
    }
}
