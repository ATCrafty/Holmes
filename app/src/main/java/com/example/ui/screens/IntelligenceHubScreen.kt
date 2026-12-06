package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.HolmesSetupConfig
import com.example.data.model.InvestigationModule
import com.example.data.model.InvestigationResult
import com.example.ui.theme.CyberAlertRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HyperViolet
import com.example.ui.theme.NeonMint
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.WikiAzure
import com.example.ui.theme.rememberReducedMotion
import com.example.ui.viewmodel.PrivacyHubViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntelligenceHubScreen(
    setupConfig: HolmesSetupConfig,
    privacyHubViewModel: PrivacyHubViewModel,
    onShowMessage: (String) -> Unit,
    onOpenFullDossier: (InvestigationResult) -> Unit,
    onOpenWebSearchTab: () -> Unit,
) {
    val uiState by privacyHubViewModel.uiState.collectAsStateWithLifecycle()
    val reducedMotion = rememberReducedMotion()
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "HOLMES 2.0 • PRIVACY INTELLIGENCE CENTER",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Inspect Exposure, Verify Breaches & Harden Accounts",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Every check connects only to public APIs or user-authorized providers with explicit evidence labels. Nothing is simulated.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Staggered Animated Module Selector Grid
                AnimatedVisibility(
                    visible = visible || reducedMotion,
                    enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 6 },
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InvestigationModule.entries.forEach { mod ->
                            val selected = uiState.selectedModule == mod
                            val (icon, accent) = when (mod) {
                                InvestigationModule.BREACH_MONITOR -> Icons.Rounded.PrivacyTip to CyberAlertRed
                                InvestigationModule.DATA_BROKERS -> Icons.Rounded.FolderShared to WikiAzure
                                InvestigationModule.API_AUDIT -> Icons.Rounded.Code to HyperViolet
                                InvestigationModule.DOMAIN_INTEL -> Icons.Rounded.Dns to ElectricCyan
                                InvestigationModule.FOOTPRINT_OSINT -> Icons.Rounded.TravelExplore to NeonMint
                                InvestigationModule.SECURITY_FEED -> Icons.Rounded.Security to SignalCoral
                            }
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { privacyHubViewModel.selectModule(mod) }
                                    .testTag("hub_module_${mod.name.lowercase()}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = mod.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Workspace
                when (uiState.selectedModule) {
                    InvestigationModule.BREACH_MONITOR -> BreachMonitorPanel(
                        uiState = uiState,
                        hasHibpKey = setupConfig.hibpApiKey.isNotBlank(),
                        viewModel = privacyHubViewModel,
                        onShowMessage = onShowMessage,
                        onOpenDossier = onOpenFullDossier,
                    )

                    InvestigationModule.DATA_BROKERS -> DataBrokersPanel(
                        uiState = uiState,
                        viewModel = privacyHubViewModel,
                    )

                    InvestigationModule.API_AUDIT -> ApiAuditAndDomainPanels(
                        isApiAudit = true,
                        uiState = uiState,
                        viewModel = privacyHubViewModel,
                        onShowMessage = onShowMessage,
                        onOpenDossier = onOpenFullDossier,
                    )

                    InvestigationModule.DOMAIN_INTEL -> ApiAuditAndDomainPanels(
                        isApiAudit = false,
                        uiState = uiState,
                        viewModel = privacyHubViewModel,
                        onShowMessage = onShowMessage,
                        onOpenDossier = onOpenFullDossier,
                    )

                    InvestigationModule.FOOTPRINT_OSINT -> {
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
                                    text = "Footprint, Photo & Cross-Web OSINT",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Run multi-wave Alpha / Pro / Ultra / Max OSINT investigations across 14 public indexes, attach live camera/gallery photos, and export reports to HTML or PDF.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = onOpenWebSearchTab,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                ) {
                                    Text("Open Web & Photo OSINT Workspace")
                                }
                            }
                        }
                    }

                    InvestigationModule.SECURITY_FEED -> SecurityFeedPanel(
                        uiState = uiState,
                        viewModel = privacyHubViewModel,
                        onShowMessage = onShowMessage,
                    )
                }
            }
        }
    }
}
