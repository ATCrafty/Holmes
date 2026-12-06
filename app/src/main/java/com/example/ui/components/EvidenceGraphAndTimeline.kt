package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EvidenceLabel
import com.example.data.model.InvestigationResult
import com.example.data.model.ProviderHealth
import com.example.data.model.ProviderStatus
import com.example.data.model.SourcePlatform
import com.example.data.model.WebSource
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.CyberAlertRed
import com.example.ui.theme.CyanGlowContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HyperViolet
import com.example.ui.theme.NeonMint
import com.example.ui.theme.NeonMintContainer
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.WikiAzure
import com.example.ui.theme.rememberReducedMotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun EvidenceBadge(label: EvidenceLabel) {
    val (bg, fg, icon) = when (label) {
        EvidenceLabel.CONFIRMED_BY_PROVIDER ->
            Triple(NeonMintContainer, NeonMint, Icons.Rounded.CheckCircle)
        EvidenceLabel.REPORTED_BY_EXTERNAL_SOURCE ->
            Triple(CyanGlowContainer, ElectricCyan, Icons.Rounded.Shield)
        EvidenceLabel.UNVERIFIED_POSSIBLE_MATCH ->
            Triple(AmberWarningContainer, AmberWarning, Icons.Rounded.QuestionMark)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = label.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun AbsenceDisclaimerCard(disclaimer: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = AmberWarningContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = AmberWarning,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = disclaimer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderHealthStrip(healthList: List<ProviderHealth>) {
    if (healthList.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "SOURCES CHECKED & STATUS (${healthList.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                healthList.forEach { ph ->
                    val fg = when (ph.status) {
                        ProviderStatus.OK -> NeonMint
                        ProviderStatus.NO_MATCH -> ElectricCyan
                        ProviderStatus.KEY_REQUIRED,
                        ProviderStatus.RATE_LIMITED,
                        -> AmberWarning
                        ProviderStatus.TIMEOUT,
                        ProviderStatus.FAILED,
                        -> CyberAlertRed
                        ProviderStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f)),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "${ph.providerName} • ${ph.status.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = fg,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (ph.detail.isNotBlank()) {
                                Text(
                                    text = ph.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveEvidenceGraph(
    query: String,
    sources: List<WebSource>,
) {
    if (sources.isEmpty()) return
    val reducedMotion = rememberReducedMotion()
    val displaySources = remember(sources) { sources.take(12) }
    var selectedSource by remember(query) { mutableStateOf<WebSource?>(displaySources.firstOrNull()) }

    val pulseScale = if (reducedMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "graph_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "node_pulse",
        )
        anim
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outline

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Hub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "INTERACTIVE EVIDENCE GRAPH (${displaySources.size} NODES)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium),
            ) {
                var nodePositions by remember(displaySources) { mutableStateOf<List<Pair<Offset, WebSource>>>(emptyList()) }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(displaySources) {
                            detectTapGestures { tap ->
                                val hit = nodePositions.minByOrNull { (pos, _) ->
                                    hypot(pos.x - tap.x, pos.y - tap.y)
                                }
                                if (hit != null && hypot(hit.first.x - tap.x, hit.first.y - tap.y) <= 44f) {
                                    selectedSource = hit.second
                                }
                            }
                        },
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = (minOf(size.width, size.height) * 0.36f).coerceAtLeast(48f)
                    val computed = displaySources.mapIndexed { idx, src ->
                        val angle = (2.0 * Math.PI * idx / displaySources.size) - Math.PI / 2.0
                        val x = center.x + (radius * cos(angle)).toFloat()
                        val y = center.y + (radius * sin(angle)).toFloat()
                        Offset(x, y) to src
                    }
                    nodePositions = computed

                    computed.forEach { (pos, src) ->
                        val isSel = selectedSource?.refId == src.refId
                        drawLine(
                            color = if (isSel) primaryColor else outlineColor.copy(alpha = 0.65f),
                            start = center,
                            end = pos,
                            strokeWidth = if (isSel) 3.5f else 1.8f,
                        )
                    }

                    // Center target node
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.22f),
                        radius = 28f * pulseScale,
                        center = center,
                    )
                    drawCircle(
                        color = primaryColor,
                        radius = 16f,
                        center = center,
                    )

                    computed.forEach { (pos, src) ->
                        val nodeColor = platformGraphColor(src.platform)
                        val isSel = selectedSource?.refId == src.refId
                        if (isSel) {
                            drawCircle(
                                color = nodeColor.copy(alpha = 0.30f),
                                radius = 22f * pulseScale,
                                center = pos,
                            )
                        }
                        drawCircle(
                            color = nodeColor,
                            radius = if (isSel) 13f else 10f,
                            center = pos,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = selectedSource != null) {
                selectedSource?.let { src ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "[${src.refId}] ${src.platform.displayName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                EvidenceBadge(label = src.evidenceLabel)
                            }
                            Text(
                                text = src.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = src.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExposureTimelineSection(result: InvestigationResult) {
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val events = remember(result) {
        buildList {
            add("Scan Executed" to "${result.module.title} checked ${result.sources.size} source(s) at ${formatter.format(Date(result.checkedAtMillis))}")
            result.sources.take(5).forEach { src ->
                val timeLabel = formatter.format(Date(src.checkedAtMillis))
                add("${src.platform.displayName} • $timeLabel" to src.title)
            }
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "EXPOSURE & VERIFICATION TIMELINE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            events.forEach { (stamp, detail) ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp)
                            .size(8.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                    Column {
                        Text(
                            text = stamp,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun platformGraphColor(platform: SourcePlatform): Color = when (platform) {
    SourcePlatform.BREACH -> CyberAlertRed
    SourcePlatform.SECURITY -> SignalCoral
    SourcePlatform.DNS -> ElectricCyan
    SourcePlatform.GITHUB -> HyperViolet
    SourcePlatform.WIKIPEDIA -> WikiAzure
    SourcePlatform.QA,
    SourcePlatform.ARCHIVE,
    -> NeonMint
    else -> ElectricCyan
}
