package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.isFirebaseConfigured
import com.example.auth.onGoogleSignInClicked
import com.example.auth.resolveDefaultWebClientId
import com.example.auth.resolveFirestoreDatabaseId
import com.example.auth.signOutUser
import com.example.data.ai.SherlockAiEngine
import com.example.data.local.AuditLogStore
import com.example.data.local.HolmesSetupConfig
import com.example.data.local.LocalSearchesStore
import com.example.data.local.SetupPreferences
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.UpdateCheckResult
import com.example.data.remote.WebInvestigationService
import com.example.data.repository.InvestigationRepository
import com.example.ui.components.AppUpdateDialog
import com.example.ui.viewmodel.CasebookUiState
import com.example.ui.viewmodel.CasebookViewModel
import com.example.ui.viewmodel.InvestigationUiState
import com.example.ui.viewmodel.InvestigationViewModel
import com.example.ui.viewmodel.PrivacyHubViewModel
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class SherlockTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HUB("Hub", Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_hub"),
    INVESTIGATE("Search", Icons.Rounded.TravelExplore, Icons.Outlined.TravelExplore, "nav_investigate"),
    CASEBOOK("Searches", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks, "nav_casebook"),
    MONITOR("Monitor", Icons.Rounded.NotificationsActive, Icons.Outlined.Notifications, "nav_monitor"),
    SOURCES("Sources", Icons.Rounded.Dns, Icons.Outlined.Dns, "nav_sources"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SherlockMainScreen(
    setupPreferences: SetupPreferences,
    setupConfig: HolmesSetupConfig,
    currentUser: FirebaseUser?,
    onOpenSetup: () -> Unit,
    onResetSetup: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val firebaseAvailable = remember(context) {
        isFirebaseConfigured(context) && resolveDefaultWebClientId(context) != null
    }
    val firestoreDbId = remember(context) { resolveFirestoreDatabaseId(context) }

    val investigationViewModel: InvestigationViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                InvestigationViewModel(
                    webService = WebInvestigationService(
                        githubTokenProvider = { setupPreferences.config.value.githubToken },
                    ),
                    aiEngine = SherlockAiEngine(
                        geminiApiKeyProvider = { setupPreferences.config.value.geminiApiKey },
                        hasAiConsentProvider = { setupPreferences.config.value.aiSynthesisConsent },
                        isFirebaseAvailable = { isFirebaseConfigured(app) },
                    ),
                    localSearchesStore = LocalSearchesStore(app),
                    hasExternalConsentProvider = { setupPreferences.config.value.externalSearchConsent },
                    hasAiConsentProvider = { setupPreferences.config.value.aiSynthesisConsent },
                )
            }
        },
    )

    val privacyHubViewModel: PrivacyHubViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                PrivacyHubViewModel(
                    setupPreferences = setupPreferences,
                    auditLogStore = AuditLogStore(app),
                )
            }
        },
    )

    val queryText by investigationViewModel.queryText.collectAsStateWithLifecycle()
    val selectedScope by investigationViewModel.selectedScope.collectAsStateWithLifecycle()
    val selectedTier by investigationViewModel.selectedTier.collectAsStateWithLifecycle()
    val selectedPhotoUri by investigationViewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    val isTemporarySearch by investigationViewModel.isTemporarySearch.collectAsStateWithLifecycle()
    val notificationsEnabled by investigationViewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val investigationState by investigationViewModel.investigationState.collectAsStateWithLifecycle()
    val crossExamineState by investigationViewModel.crossExamineState.collectAsStateWithLifecycle()
    val sessionHistory by investigationViewModel.sessionHistory.collectAsStateWithLifecycle()
    val actionMessage by investigationViewModel.actionMessage.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(SherlockTab.HUB) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var updateCheckResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            investigationViewModel.clearMessage()
        }
    }

    LaunchedEffect(setupConfig.updateRepo, setupConfig.autoUpdateEnabled) {
        if (setupConfig.autoUpdateEnabled && setupConfig.updateRepo.isNotBlank()) {
            isCheckingUpdates = true
            val result = AppUpdateChecker.checkForUpdate(
                repoSlug = setupConfig.updateRepo,
                githubToken = setupConfig.githubToken,
            )
            updateCheckResult = result
            isCheckingUpdates = false
            if (result is UpdateCheckResult.Available) {
                showUpdateDialog = true
            }
        }
    }

    if (showUpdateDialog) {
        AppUpdateDialog(
            initialRepo = setupConfig.updateRepo,
            initialAutoCheck = setupConfig.autoUpdateEnabled,
            isChecking = isCheckingUpdates,
            checkResult = updateCheckResult,
            onDismiss = { showUpdateDialog = false },
            onCheckNow = { repoSlug, autoCheck ->
                setupPreferences.saveUpdateSettings(
                    updateRepo = repoSlug,
                    autoUpdateEnabled = autoCheck,
                )
                scope.launch {
                    isCheckingUpdates = true
                    updateCheckResult = AppUpdateChecker.checkForUpdate(
                        repoSlug = repoSlug,
                        githubToken = setupConfig.githubToken,
                    )
                    isCheckingUpdates = false
                }
            },
            onShowMessage = investigationViewModel::showMessage,
        )
    }

    val casebookViewModel: CasebookViewModel? = if (currentUser != null && !firestoreDbId.isNullOrBlank()) {
        val uid = currentUser.uid
        key(uid) {
            viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val db = FirebaseFirestore.getInstance(firestoreDbId)
                        CasebookViewModel(
                            repository = InvestigationRepository(db),
                            currentUserId = uid,
                        )
                    }
                },
            )
        }
    } else {
        null
    }

    val casebookState = casebookViewModel?.casebookState?.collectAsStateWithLifecycle()?.value
    val isSaving = casebookViewModel?.isSaving?.collectAsStateWithLifecycle()?.value ?: false

    val triggerGoogleSignIn: () -> Unit = {
        authError = null
        isSigningIn = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isSigningIn = false
                investigationViewModel.showMessage("Signed in. Cloud sync enabled for Searches.")
            },
            onAuthError = { msg ->
                isSigningIn = false
                authError = msg
                investigationViewModel.showMessage(msg)
            },
            scope = scope,
            onAuthCancelled = { isSigningIn = false },
        )
    }

    val runSearch: (String?) -> Unit = { explicit ->
        investigationViewModel.investigate(
            context = context,
            explicitQuery = explicit,
            onAutoSave = { result ->
                casebookViewModel?.saveInvestigation(
                    result = result,
                    onSaved = { docId -> investigationViewModel.markCurrentAsSaved(docId) },
                    onError = { },
                )
            },
        )
    }

    BackHandler(
        enabled = activeTab != SherlockTab.HUB || investigationState !is InvestigationUiState.Idle,
    ) {
        if (activeTab == SherlockTab.INVESTIGATE && investigationState !is InvestigationUiState.Idle) {
            investigationViewModel.resetToHome()
        } else {
            activeTab = SherlockTab.HUB
        }
    }

    val savedCount = if (casebookViewModel != null) {
        (casebookState as? CasebookUiState.Success)?.items?.size ?: 0
    } else {
        sessionHistory.size
    }

    val profileName = currentUser?.displayName?.takeIf { it.isNotBlank() }
        ?: setupConfig.accountName.ifBlank { "User" }
    val profileEmail = currentUser?.email?.takeIf { it.isNotBlank() }
        ?: setupConfig.accountEmail

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_sherlock_logo),
                                    contentDescription = "Holmes shield logo",
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                                Column {
                                    Text(
                                        text = "${stringResource(id = R.string.app_name)} 2.0",
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Privacy & OSINT Intelligence",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        },
                        actions = {
                            Box {
                                IconButton(
                                    onClick = { showAccountMenu = true },
                                    modifier = Modifier.size(48.dp).testTag("account_menu_button"),
                                ) {
                                    val photoUrl = currentUser?.photoUrl
                                    if (photoUrl != null) {
                                        AsyncImage(
                                            model = photoUrl,
                                            contentDescription = "User profile",
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.AccountCircle,
                                            contentDescription = "Account menu",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showAccountMenu,
                                    onDismissRequest = { showAccountMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(profileName, style = MaterialTheme.typography.titleSmall)
                                                if (profileEmail.isNotBlank()) {
                                                    Text(
                                                        text = profileEmail,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        },
                                        onClick = { showAccountMenu = false },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Setup & API Keys") },
                                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                                        onClick = {
                                            showAccountMenu = false
                                            onOpenSetup()
                                        },
                                        modifier = Modifier.testTag("open_setup_menu_item"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text("App Updates (${AppUpdateChecker.currentVersionDisplay()})") },
                                        leadingIcon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
                                        onClick = {
                                            showAccountMenu = false
                                            showUpdateDialog = true
                                        },
                                        modifier = Modifier.testTag("open_updates_menu_item"),
                                    )
                                    if (firebaseAvailable && currentUser == null) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(id = R.string.auth_sign_in_cta)) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null) },
                                            onClick = {
                                                showAccountMenu = false
                                                triggerGoogleSignIn()
                                            },
                                            modifier = Modifier.testTag("menu_sign_in_item"),
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Sign Out & Clear Setup") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null) },
                                        onClick = {
                                            showAccountMenu = false
                                            if (currentUser != null) {
                                                signOutUser(context, credentialManager, scope) {
                                                    onResetSetup()
                                                }
                                            } else {
                                                onResetSetup()
                                            }
                                        },
                                        modifier = Modifier.testTag("sign_out_menu_item"),
                                    )
                                }
                            }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            SherlockTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        val iconVector = if (selected) tab.selectedIcon else tab.unselectedIcon
                                        if (tab == SherlockTab.CASEBOOK && savedCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = MaterialTheme.colorScheme.primary,
                                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                                    ) { Text(savedCount.toString()) }
                                                },
                                            ) {
                                                Icon(imageVector = iconVector, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(imageVector = iconVector, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.size(16.dp))
                        SherlockTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    val iconVector = if (selected) tab.selectedIcon else tab.unselectedIcon
                                    if (tab == SherlockTab.CASEBOOK && savedCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                                ) { Text(savedCount.toString()) }
                                            },
                                        ) {
                                            Icon(imageVector = iconVector, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(imageVector = iconVector, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        SherlockTab.HUB -> IntelligenceHubScreen(
                            setupConfig = setupConfig,
                            privacyHubViewModel = privacyHubViewModel,
                            onShowMessage = investigationViewModel::showMessage,
                            onOpenFullDossier = { result ->
                                investigationViewModel.openResult(result)
                                activeTab = SherlockTab.INVESTIGATE
                            },
                            onOpenWebSearchTab = { activeTab = SherlockTab.INVESTIGATE },
                        )

                        SherlockTab.INVESTIGATE -> InvestigateScreen(
                            queryText = queryText,
                            selectedScope = selectedScope,
                            selectedTier = selectedTier,
                            selectedPhotoUri = selectedPhotoUri,
                            isTemporarySearch = isTemporarySearch,
                            notificationsEnabled = notificationsEnabled,
                            uiState = investigationState,
                            crossExamineState = crossExamineState,
                            isSaving = isSaving,
                            onQueryChange = investigationViewModel::updateQuery,
                            onScopeSelect = investigationViewModel::selectScope,
                            onTierSelect = investigationViewModel::selectTier,
                            onPhotoSelect = investigationViewModel::selectPhoto,
                            onToggleTemporarySearch = investigationViewModel::toggleTemporarySearch,
                            onToggleNotifications = investigationViewModel::setNotificationsEnabled,
                            onShowMessage = investigationViewModel::showMessage,
                            onInvestigate = runSearch,
                            onCancelResearch = investigationViewModel::cancelResearch,
                            onSaveToCasebook = {
                                val current = (investigationState as? InvestigationUiState.Success)?.result
                                    ?: return@InvestigateScreen
                                if (casebookViewModel != null) {
                                    casebookViewModel.saveInvestigation(
                                        result = current,
                                        onSaved = { docId ->
                                            investigationViewModel.markCurrentAsSaved(docId)
                                            investigationViewModel.showMessage("Saved to Searches.")
                                        },
                                        onError = { investigationViewModel.showMessage(it) },
                                    )
                                } else {
                                    investigationViewModel.markCurrentAsSaved("local_${current.query.hashCode()}")
                                    investigationViewModel.showMessage("Saved in Searches on this device.")
                                }
                            },
                            onAskFollowUp = investigationViewModel::askFollowUp,
                        )

                        SherlockTab.CASEBOOK -> {
                            if (casebookViewModel != null && casebookState != null) {
                                AuthenticatedCasebookScreen(
                                    casebookState = casebookState,
                                    isTemporarySearch = isTemporarySearch,
                                    onToggleTemporarySearch = investigationViewModel::toggleTemporarySearch,
                                    onStartTemporarySearch = { activeTab = SherlockTab.INVESTIGATE },
                                    onOpenInvestigation = { saved ->
                                        investigationViewModel.openResult(saved.toInvestigationResult())
                                        activeTab = SherlockTab.INVESTIGATE
                                    },
                                    onTogglePin = { saved ->
                                        casebookViewModel.togglePin(saved = saved, onError = { investigationViewModel.showMessage(it) })
                                    },
                                    onRenameInvestigation = { saved, newTitle ->
                                        casebookViewModel.renameInvestigation(
                                            saved = saved,
                                            newTitle = newTitle,
                                            onRenamed = { investigationViewModel.showMessage("Renamed search.") },
                                            onError = { investigationViewModel.showMessage(it) },
                                        )
                                    },
                                    onDeleteInvestigation = { saved ->
                                        casebookViewModel.deleteInvestigation(
                                            saved = saved,
                                            onDeleted = {
                                                investigationViewModel.clearSavedIdIfMatches(saved.id)
                                                investigationViewModel.showMessage("Deleted search.")
                                            },
                                            onError = { investigationViewModel.showMessage(it) },
                                        )
                                    },
                                )
                            } else {
                                GuestCasebookScreen(
                                    sessionHistory = sessionHistory,
                                    isTemporarySearch = isTemporarySearch,
                                    firebaseAvailable = firebaseAvailable,
                                    isSigningIn = isSigningIn,
                                    authError = authError,
                                    onToggleTemporarySearch = investigationViewModel::toggleTemporarySearch,
                                    onStartTemporarySearch = { activeTab = SherlockTab.INVESTIGATE },
                                    onGoogleSignInClick = triggerGoogleSignIn,
                                    onOpenSessionResult = { res ->
                                        investigationViewModel.openResult(res)
                                        activeTab = SherlockTab.INVESTIGATE
                                    },
                                    onRenameSessionResult = { res, newTitle ->
                                        investigationViewModel.renameSessionSearch(res, newTitle)
                                        investigationViewModel.showMessage("Renamed search.")
                                    },
                                    onDeleteSessionResult = { res ->
                                        investigationViewModel.deleteSessionSearch(res)
                                        investigationViewModel.showMessage("Deleted search.")
                                    },
                                )
                            }
                        }

                        SherlockTab.MONITOR -> MonitoringScreen(
                            setupPreferences = setupPreferences,
                            setupConfig = setupConfig,
                            privacyHubViewModel = privacyHubViewModel,
                            onShowMessage = investigationViewModel::showMessage,
                            onDeleteAllUserData = {
                                scope.launch {
                                    investigationViewModel.clearAllLocalHistory()
                                    privacyHubViewModel.clearLocalAuditLog()
                                    if (currentUser != null && !firestoreDbId.isNullOrBlank()) {
                                        runCatching {
                                            val repo = InvestigationRepository(FirebaseFirestore.getInstance(firestoreDbId))
                                            repo.deleteAllUserInvestigations(currentUser.uid)
                                        }
                                    }
                                    context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                                    onResetSetup()
                                }
                            },
                        )

                        SherlockTab.SOURCES -> SourceManagerScreen(
                            setupPreferences = setupPreferences,
                            setupConfig = setupConfig,
                            privacyHubViewModel = privacyHubViewModel,
                            onOpenSetup = onOpenSetup,
                        )
                    }
                }
            }
        }
    }
}
