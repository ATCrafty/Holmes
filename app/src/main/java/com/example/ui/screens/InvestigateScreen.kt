package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.InvestigationResult
import com.example.data.model.ResearchModelTier
import com.example.data.model.ResearchProgress
import com.example.data.model.SearchScope
import com.example.export.CameraFileHelper
import com.example.export.DossierExporter
import com.example.notifications.ResearchNotificationHelper
import com.example.ui.components.InvestigationDossierView
import com.example.ui.components.PlatformPill
import com.example.ui.theme.HyperViolet
import com.example.ui.theme.NeonMint
import com.example.ui.theme.SignalCoral
import com.example.ui.viewmodel.CrossExamineState
import com.example.ui.viewmodel.InvestigationUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SUGGESTED_SEARCHES = listOf(
    "Tell me some well-known .onion websites and how Tor works",
    "Open-source AI models discussion on Reddit, GitHub and arXiv",
    "mozilla.org security advisories and archive history",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvestigateScreen(
    queryText: String,
    selectedScope: SearchScope,
    selectedTier: ResearchModelTier,
    selectedPhotoUri: Uri?,
    isTemporarySearch: Boolean,
    notificationsEnabled: Boolean,
    uiState: InvestigationUiState,
    crossExamineState: CrossExamineState,
    isSaving: Boolean,
    onQueryChange: (String) -> Unit,
    onScopeSelect: (SearchScope) -> Unit,
    onTierSelect: (ResearchModelTier) -> Unit,
    onPhotoSelect: (Uri?) -> Unit,
    onToggleTemporarySearch: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onInvestigate: (String?) -> Unit,
    onCancelResearch: () -> Unit,
    onSaveToCasebook: () -> Unit,
    onAskFollowUp: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var showCoverageInfo by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html"),
        onResult = { uri ->
            val current = (uiState as? InvestigationUiState.Success)?.result ?: return@rememberLauncherForActivityResult
            if (uri != null) {
                scope.launch {
                    DossierExporter.exportToHtml(context, uri, current)
                        .onSuccess { onShowMessage("Exported HTML dossier successfully.") }
                        .onFailure { onShowMessage("HTML export failed: ${it.localizedMessage}") }
                }
            }
        },
    )

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
        onResult = { uri ->
            val current = (uiState as? InvestigationUiState.Success)?.result ?: return@rememberLauncherForActivityResult
            if (uri != null) {
                scope.launch {
                    DossierExporter.exportToPdf(context, uri, current)
                        .onSuccess { onShowMessage("Exported PDF dossier successfully.") }
                        .onFailure { onShowMessage("PDF export failed: ${it.localizedMessage}") }
                }
            }
        },
    )

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onPhotoSelect(uri)
            }
        },
    )

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val captured = pendingCameraUri
            if (success && captured != null) {
                onPhotoSelect(captured)
            }
        },
    )

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                val uri = CameraFileHelper.createCameraImageUri(context)
                pendingCameraUri = uri
                takePictureLauncher.launch(uri)
            } else {
                onShowMessage("Camera permission denied. You can still pick a photo from Gallery.")
            }
        },
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            onToggleNotifications(granted)
            onShowMessage(
                if (granted) "Completion notifications enabled."
                else "Notification permission denied. Alerts stay off.",
            )
        },
    )

    fun launchLiveCamera() {
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPerm) {
            val uri = CameraFileHelper.createCameraImageUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun startSearchWithNotifyCheck(explicit: String? = null) {
        keyboard?.hide()
        if (notificationsEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ResearchNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onInvestigate(explicit)
    }

    val isSearching = uiState is InvestigationUiState.Researching
    val activeStep = when (uiState) {
        is InvestigationUiState.Success -> 3
        is InvestigationUiState.Researching -> 2
        else -> if (queryText.isNotBlank() || selectedPhotoUri != null) 1 else 0
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Guided Stepper Strip
                GuidedStepperStrip(activeStep = activeStep)

                // Interactive Search Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isTemporarySearch) HyperViolet.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = queryText,
                            onValueChange = onQueryChange,
                            placeholder = {
                                Text(
                                    text = stringResource(id = R.string.search_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingIcon = {
                                if (queryText.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onQueryChange("") },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("clear_query_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search query",
                                        )
                                    }
                                }
                            },
                            singleLine = false,
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { startSearchWithNotifyCheck(null) },
                            ),
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_query_input"),
                        )

                        // Interactive Action Chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InteractiveControlChip(
                                icon = Icons.Rounded.PhotoCamera,
                                label = "Live Camera",
                                selected = false,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { launchLiveCamera() },
                                testTag = "camera_capture_button",
                            )
                            InteractiveControlChip(
                                icon = Icons.Rounded.PhotoLibrary,
                                label = "Gallery",
                                selected = false,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    galleryPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                testTag = "gallery_pick_button",
                            )
                            InteractiveControlChip(
                                icon = if (isTemporarySearch) Icons.Rounded.VisibilityOff else Icons.Outlined.Visibility,
                                label = if (isTemporarySearch) "Temporary On" else "Temporary",
                                selected = isTemporarySearch,
                                accentColor = HyperViolet,
                                onClick = onToggleTemporarySearch,
                                testTag = "temporary_mode_toggle",
                            )
                            InteractiveControlChip(
                                icon = if (notificationsEnabled) Icons.Rounded.NotificationsActive else Icons.Outlined.Notifications,
                                label = if (notificationsEnabled) "Alerts On" else "Alerts Off",
                                selected = notificationsEnabled,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    val next = !notificationsEnabled
                                    if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !ResearchNotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onToggleNotifications(next)
                                    }
                                },
                                testTag = "notify_toggle",
                            )
                        }

                        // Selected Photo Attachment Preview
                        AnimatedVisibility(visible = selectedPhotoUri != null) {
                            if (selectedPhotoUri != null) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        AsyncImage(
                                            model = selectedPhotoUri,
                                            contentDescription = "Attached photo for search",
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Photo Attached",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                text = "Searches public web, Wikimedia & social matches",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onPhotoSelect(null) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("remove_photo_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove attached photo",
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 4-Tier Segmented Selector: Alpha | Pro | Ultra | Max
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ResearchModelTier.entries.forEach { tier ->
                                val selected = selectedTier == tier
                                val accent = if (tier == ResearchModelTier.MAX) SignalCoral else MaterialTheme.colorScheme.primary
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onTierSelect(tier) }
                                        .testTag("model_tier_${tier.name.lowercase()}"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = tier.shortName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${selectedTier.displayName} • ${selectedTier.description}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { showCoverageInfo = !showCoverageInfo },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("coverage_info_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Source coverage info",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        AnimatedVisibility(visible = showCoverageInfo) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Text(
                                    text = "Live clearnet index: Wikipedia, Wikimedia Commons, Reddit (+ comments), Bluesky, Mastodon, GitHub, Hacker News, StackOverflow, arXiv, OpenAlex, Internet Archive, Wayback Machine, crt.sh, NVD CVE & DuckDuckGo. Also answers documented .onion/Tor questions using reference sources. Private accounts and illicit dumps are excluded and never simulated.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        // Compact Scope Row
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SearchScope.entries.forEach { scopeItem ->
                                val selected = selectedScope == scopeItem
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onScopeSelect(scopeItem) }
                                        .testTag("scope_chip_${scopeItem.name.lowercase()}"),
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Text(
                                        text = scopeItem.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { startSearchWithNotifyCheck(null) },
                            enabled = (queryText.isNotBlank() || selectedPhotoUri != null) && !isSearching,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("investigate_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isTemporarySearch) HyperViolet else MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isTemporarySearch -> "Temporary Search • ${selectedTier.shortName}"
                                    selectedPhotoUri != null && queryText.isBlank() -> "Search Photo • ${selectedTier.shortName}"
                                    else -> "${stringResource(id = R.string.search_action)} • ${selectedTier.shortName}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Active Output
                when (uiState) {
                    InvestigationUiState.Idle -> {
                        SimpleIdleSection(
                            onPromptSelect = { prompt -> startSearchWithNotifyCheck(prompt) },
                        )
                    }

                    is InvestigationUiState.Researching -> {
                        LiveResearchProgressCard(
                            query = uiState.query,
                            tier = uiState.tier,
                            progress = uiState.progress,
                            onCancel = onCancelResearch,
                        )
                    }

                    is InvestigationUiState.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = "Search Interrupted",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Button(
                                    onClick = { startSearchWithNotifyCheck(uiState.query) },
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    is InvestigationUiState.Success -> {
                        val slug = uiState.result.query.lowercase()
                            .replace(Regex("[^a-z0-9]+"), "_")
                            .trim('_')
                            .take(28)
                            .ifBlank { "holmes_dossier" }
                        InvestigationDossierView(
                            result = uiState.result,
                            crossExamineState = crossExamineState,
                            isSaving = isSaving,
                            onSaveClick = onSaveToCasebook,
                            onShareClick = {
                                val shareText = formatShareBrief(uiState.result)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Holmes Research: ${uiState.result.query}")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Dossier"))
                            },
                            onExportHtmlClick = { exportHtmlLauncher.launch("${slug}_holmes2.html") },
                            onExportPdfClick = { exportPdfLauncher.launch("${slug}_holmes2.pdf") },
                            onFollowUpQueryClick = { lead -> startSearchWithNotifyCheck(lead) },
                            onAskFollowUp = onAskFollowUp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidedStepperStrip(activeStep: Int) {
    val steps = listOf("Input", "Sources", "Scan", "Dossier")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        steps.forEachIndexed { idx, label ->
            val reached = idx <= activeStep
            val current = idx == activeStep
            val color = when {
                current -> MaterialTheme.colorScheme.primary
                reached -> NeonMint
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(
                            color = if (reached) color else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(999.dp),
                        ),
                )
                Text(
                    text = "${idx + 1}. $label",
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun InteractiveControlChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveResearchProgressCard(
    query: String,
    tier: ResearchModelTier,
    progress: ResearchProgress,
    onCancel: () -> Unit,
) {
    var elapsedSeconds by remember(query, tier) { mutableIntStateOf(0) }
    LaunchedEffect(query, tier) {
        while (true) {
            delay(1_000L)
            elapsedSeconds++
        }
    }

    val animatedFraction by androidx.compose.animation.core.animateFloatAsState(
        targetValue = progress.fraction,
        label = "research_progress",
    )
    val percent = (animatedFraction * 100).toInt()
    val elapsedLabel = "%02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("research_progress_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${tier.displayName} • $percent%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "$elapsedLabel elapsed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LinearProgressIndicator(
                progress = { animatedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = progress.stageLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = progress.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (progress.platformCounts.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    progress.platformCounts.forEach { (platform, count) ->
                        PlatformPill(
                            platform = platform,
                            label = "${platform.displayName}: $count",
                        )
                    }
                }
            }

            if (progress.logEntries.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        progress.logEntries.takeLast(5).forEach { entry ->
                            Text(
                                text = entry,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Indexed ${progress.sourcesFound} live nodes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_research_button"),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun SimpleIdleSection(
    onPromptSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "SUGGESTED RESEARCH",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SUGGESTED_SEARCHES.forEachIndexed { index, prompt ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onPromptSelect(prompt) }
                    .testTag("suggested_prompt_$index"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun formatShareBrief(result: InvestigationResult): String = buildString {
    appendLine("HOLMES 2.0 — ${result.module.title.uppercase()} (${result.modelTier.displayName})")
    appendLine("Query: ${result.query}")
    appendLine("Disclaimer: ${result.absenceDisclaimer}")
    if (!result.photoVisualSummary.isNullOrBlank()) {
        appendLine("Photo Context: ${result.photoVisualSummary}")
    }
    appendLine()
    appendLine("VERDICT:")
    appendLine(result.verdict)
    appendLine()
    appendLine("SUMMARY:")
    appendLine(result.executiveSummary)
    if (result.keyFacts.isNotEmpty()) {
        appendLine()
        appendLine("KEY FINDINGS:")
        result.keyFacts.forEach { clue ->
            appendLine("• [${clue.evidenceLabel.displayName}] [${clue.category.label}] ${clue.fact} (${clue.sourceRef})")
        }
    }
    appendLine()
    appendLine("SOURCES (${result.sources.size}):")
    result.sources.take(18).forEach { src ->
        appendLine("[${src.refId}] (${src.evidenceLabel.displayName}) ${src.title} — ${src.url}")
    }
}
