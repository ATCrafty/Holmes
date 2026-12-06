package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BrokerCategory
import com.example.data.model.InvestigationResult
import com.example.data.remote.HibpBreachService
import com.example.ui.components.AbsenceDisclaimerCard
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.ProviderHealthStrip
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyberAlertRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMint
import com.example.ui.viewmodel.PrivacyHubUiState
import com.example.ui.viewmodel.PrivacyHubViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BreachMonitorPanel(
    uiState: PrivacyHubUiState,
    hasHibpKey: Boolean,
    viewModel: PrivacyHubViewModel,
    onShowMessage: (String) -> Unit,
    onOpenDossier: (InvestigationResult) -> Unit,
) {
    val context = LocalContext.current
    var emailInput by remember { mutableStateOf("") }
    var catalogueFilter by remember { mutableStateOf("") }
    var passphraseInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Personal Data Breach Scanner",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (hasHibpKey) {
                        "Check a user-owned email via Have I Been Pwned v3 API."
                    } else {
                        "Email lookup requires an HIBP API key in Setup/Sources. Public breach catalogue & k-Anonymity passphrase check work without a key."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    label = { Text("Your Email Address") },
                    placeholder = { Text("you@example.com") },
                    leadingIcon = { Icon(imageVector = Icons.Rounded.Email, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("hub_breach_email_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { viewModel.checkEmailBreaches(emailInput, onShowMessage) },
                        enabled = !uiState.isScanningBreach && emailInput.isNotBlank(),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("hub_breach_scan_button"),
                    ) {
                        if (uiState.isScanningBreach) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(imageVector = Icons.Rounded.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check Email")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.buildBreachDossier(emailInput.trim())?.let(onOpenDossier)
                                ?: onShowMessage("Run a breach or catalogue check first to build a dossier.")
                        },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Dossier")
                    }
                }

                uiState.emailHealth?.let { ProviderHealthStrip(listOf(it)) }

                uiState.emailFindings.forEach { finding ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, CyberAlertRed.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${finding.title} (${finding.breachDate})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CyberAlertRed,
                                )
                                EvidenceBadge(label = finding.evidenceLabel)
                            }
                            if (finding.dataClasses.isNotEmpty()) {
                                Text(
                                    text = "Exposed categories: ${finding.dataClasses.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(HibpBreachService.MOZILLA_MONITOR_URL))) }
                        },
                        modifier = Modifier.height(40.dp),
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mozilla Monitor", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(HibpBreachService.GOOGLE_SECURITY_CHECKUP_URL))) }
                        },
                        modifier = Modifier.height(40.dp),
                    ) {
                        Icon(imageVector = Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Google Security Checkup", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Keyless k-Anonymity Passphrase Exposure Check
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(imageVector = Icons.Rounded.Password, contentDescription = null, tint = NeonMint)
                    Text(
                        text = "Keyless Password k-Anonymity Check",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = "Passphrase is hashed locally (SHA-1) and only the first 5 hex characters leave your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = passphraseInput,
                    onValueChange = { passphraseInput = it },
                    label = { Text("Passphrase to Test") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(imageVector = Icons.Rounded.Lock, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("hub_kanon_password_input"),
                )
                Button(
                    onClick = { viewModel.checkPasswordKAnonymity(passphraseInput, onShowMessage) },
                    enabled = !uiState.isCheckingPassword && passphraseInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("hub_kanon_check_button"),
                ) {
                    Text(if (uiState.isCheckingPassword) "Checking SHA-1 prefix…" else "Check Exposure Safely")
                }
                uiState.passwordResult?.let { res ->
                    val fg = if (res.errorMessage != null) AmberWarning else if (res.isExposed) CyberAlertRed else NeonMint
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = res.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = fg,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }

        // Public HIBP Breach Catalogue (Keyless)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Documented Public Breach Directory",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedTextField(
                    value = catalogueFilter,
                    onValueChange = { catalogueFilter = it },
                    label = { Text("Filter Service or Domain (Optional)") },
                    placeholder = { Text("e.g., adobe, linkedin, canva") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { viewModel.loadBreachCatalogue(catalogueFilter, onShowMessage) },
                    enabled = !uiState.isScanningBreach,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Load Documented Incidents")
                }
                uiState.breachCatalogue.take(8).forEach { b ->
                    Text(
                        text = "• ${b.title} (${b.breachDate}) — ${b.pwnCount} records • ${b.dataClasses.take(4).joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataBrokersPanel(
    uiState: PrivacyHubUiState,
    viewModel: PrivacyHubViewModel,
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AbsenceDisclaimerCard(
            disclaimer = "Data Broker Intelligence is a curated compliance directory. None of these organizations are scanned automatically without a formal API.",
        )
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                viewModel.filterBrokers(it, uiState.brokerCategory)
            },
            label = { Text("Search Credit Bureaus & Brokers") },
            leadingIcon = { Icon(imageVector = Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("hub_broker_search_input"),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BrokerCategoryChip("All", uiState.brokerCategory == null) {
                viewModel.filterBrokers(searchQuery, null)
            }
            BrokerCategory.entries.forEach { cat ->
                BrokerCategoryChip(cat.displayName, uiState.brokerCategory == cat) {
                    viewModel.filterBrokers(searchQuery, cat)
                }
            }
        }
        uiState.brokerResults.forEach { entry ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = entry.category.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Categories: ${entry.dataCategories.joinToString(", ")} • Regions: ${entry.regions}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = entry.verificationNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning,
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.optOutUrl))) }
                        },
                        modifier = Modifier.height(40.dp),
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Privacy / Opt-Out", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun BrokerCategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun ApiAuditAndDomainPanels(
    isApiAudit: Boolean,
    uiState: PrivacyHubUiState,
    viewModel: PrivacyHubViewModel,
    onShowMessage: (String) -> Unit,
    onOpenDossier: (InvestigationResult) -> Unit,
) {
    var repoInput by remember { mutableStateOf("") }
    var domainInput by remember { mutableStateOf("") }

    if (isApiAudit) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Authorized GitHub Repository Secret Audit",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Audits tracked sensitive files (.env, keystores, service accounts) and secret-scanning alerts without storing or displaying raw secrets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("Authorized Repo (owner/repo or URL)") },
                        leadingIcon = { Icon(imageVector = Icons.Rounded.Code, contentDescription = null) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("hub_repo_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.auditRepository(repoInput, onShowMessage) },
                            enabled = !uiState.isAuditingRepo && repoInput.isNotBlank(),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("hub_repo_audit_button"),
                        ) {
                            Text(if (uiState.isAuditingRepo) "Auditing…" else "Audit Repo")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.buildSecretAuditDossier()?.let(onOpenDossier)
                                    ?: onShowMessage("Audit a repository first to build a dossier.")
                            },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Dossier")
                        }
                    }
                    ProviderHealthStrip(uiState.secretHealth)
                    uiState.secretFindings.forEach { f ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${f.severity} • ${f.ruleName}", style = MaterialTheme.typography.labelLarge, color = AmberWarning)
                                Text(f.filePath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(f.guidance, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Domain, DNS & Certificate Transparency Intel",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = domainInput,
                        onValueChange = { domainInput = it },
                        label = { Text("Domain Name") },
                        placeholder = { Text("example.com") },
                        leadingIcon = { Icon(imageVector = Icons.Rounded.Dns, contentDescription = null) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("hub_domain_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.inspectDomain(domainInput, onShowMessage) },
                            enabled = !uiState.isInspectingDomain && domainInput.isNotBlank(),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("hub_domain_scan_button"),
                        ) {
                            Text(if (uiState.isInspectingDomain) "Inspecting…" else "Inspect Domain")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.buildDomainDossier()?.let(onOpenDossier)
                                    ?: onShowMessage("Inspect a domain first to build a dossier.")
                            },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Dossier")
                        }
                    }
                    uiState.domainReport?.let { rep ->
                        ProviderHealthStrip(rep.providerHealth)
                        if (rep.dnsRecords.isNotEmpty()) {
                            Text(
                                text = "DNS Records (${rep.dnsRecords.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            rep.dnsRecords.take(8).forEach { rec ->
                                Text(
                                    text = "${rec.recordType}: ${rec.value}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (rep.ctSubdomains.isNotEmpty()) {
                            Text(
                                text = "CT Subdomains (${rep.ctSubdomains.size}): ${rep.ctSubdomains.take(10).joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SecurityFeedPanel(
    uiState: PrivacyHubUiState,
    viewModel: PrivacyHubViewModel,
    onShowMessage: (String) -> Unit,
) {
    var keyword by remember { mutableStateOf("") }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(imageVector = Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("NIST NVD Security Advisories", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            OutlinedTextField(
                value = keyword,
                onValueChange = { keyword = it },
                label = { Text("Vendor, Library or CVE Keyword") },
                placeholder = { Text("e.g., openssl, android, chrome") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { viewModel.loadSecurityFeed(keyword, onShowMessage) },
                enabled = !uiState.isLoadingFeed,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(if (uiState.isLoadingFeed) "Fetching NVD Feed…" else "Fetch Latest Advisories")
            }
            uiState.securityFeedHealth?.let { ProviderHealthStrip(listOf(it)) }
            uiState.securityFeedCves.forEach { cve ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(cve.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(cve.snippet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
