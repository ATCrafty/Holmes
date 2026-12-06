package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.isFirebaseConfigured
import com.example.auth.onGoogleSignInClicked
import com.example.auth.resolveDefaultWebClientId
import com.example.data.local.HolmesSetupConfig
import com.example.ui.theme.NeonMint
import com.google.firebase.auth.FirebaseUser

@Composable
fun SetupScreen(
    initialConfig: HolmesSetupConfig,
    currentUser: FirebaseUser?,
    onCompleteSetup: (
        accountName: String,
        accountEmail: String,
        geminiApiKey: String,
        githubToken: String,
        hibpApiKey: String,
        updateRepo: String,
        externalSearchConsent: Boolean,
        aiSynthesisConsent: Boolean,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val firebaseAvailable = remember(context) {
        isFirebaseConfigured(context) && resolveDefaultWebClientId(context) != null
    }

    var accountName by remember(initialConfig.accountName, currentUser) {
        mutableStateOf(
            currentUser?.displayName?.takeIf { it.isNotBlank() } ?: initialConfig.accountName,
        )
    }
    var accountEmail by remember(initialConfig.accountEmail, currentUser) {
        mutableStateOf(
            currentUser?.email?.takeIf { it.isNotBlank() } ?: initialConfig.accountEmail,
        )
    }
    var geminiApiKey by remember(initialConfig.geminiApiKey) {
        mutableStateOf(initialConfig.geminiApiKey)
    }
    var hibpApiKey by remember(initialConfig.hibpApiKey) {
        mutableStateOf(initialConfig.hibpApiKey)
    }
    var githubToken by remember(initialConfig.githubToken) {
        mutableStateOf(initialConfig.githubToken)
    }
    var updateRepo by remember(initialConfig.updateRepo) {
        mutableStateOf(initialConfig.updateRepo)
    }
    var externalSearchConsent by remember(initialConfig.externalSearchConsent, initialConfig.setupCompleted) {
        mutableStateOf(if (initialConfig.setupCompleted) initialConfig.externalSearchConsent else true)
    }
    var aiSynthesisConsent by remember(initialConfig.aiSynthesisConsent, initialConfig.setupCompleted) {
        mutableStateOf(if (initialConfig.setupCompleted) initialConfig.aiSynthesisConsent else true)
    }

    var showGeminiKey by remember { mutableStateOf(false) }
    var showHibpKey by remember { mutableStateOf(false) }
    var showGithubToken by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .size(78.dp)
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    shape = CircleShape,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_sherlock_logo),
                        contentDescription = "Holmes shield logo",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "SHERLOCK HOLMES 2.0 SETUP",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Privacy & Intelligence Workspace",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Sign in and configure your credentials. All secrets are encrypted locally using Android Keystore & Jetpack DataStore.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                // Step 1: Account Login
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "1. Account Login (Required)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        if (currentUser != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = NeonMint.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.4f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = NeonMint,
                                    )
                                    Column {
                                        Text(
                                            text = "Signed in as ${currentUser.displayName ?: "Google User"}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = currentUser.email.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            if (firebaseAvailable) {
                                OutlinedButton(
                                    onClick = {
                                        validationError = null
                                        isSigningIn = true
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = { isSigningIn = false },
                                            onAuthError = { msg ->
                                                isSigningIn = false
                                                validationError = msg
                                            },
                                            scope = scope,
                                            onAuthCancelled = { isSigningIn = false },
                                        )
                                    },
                                    enabled = !isSigningIn,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("setup_google_signin_button"),
                                ) {
                                    if (isSigningIn) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Connecting Google…")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Public,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Sign in with Google")
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = accountName,
                                onValueChange = { accountName = it },
                                label = { Text("Display Name") },
                                placeholder = { Text("e.g., Alex") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setup_name_input"),
                            )

                            OutlinedTextField(
                                value = accountEmail,
                                onValueChange = { accountEmail = it },
                                label = { Text("Login Email") },
                                placeholder = { Text("you@example.com") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Email,
                                        contentDescription = null,
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next,
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setup_email_input"),
                            )
                        }
                    }
                }

                // Step 2: Explicit Privacy Consent & Data Minimization
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "2. Privacy & Query Consent",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "External Provider Lookups",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Send only minimal identifiers (email, domain, authorized repo, or query) when you start a check.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = externalSearchConsent,
                                onCheckedChange = { externalSearchConsent = it },
                                modifier = Modifier.testTag("setup_external_consent_switch"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Gemini AI Synthesis & Photo Analysis",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Optional: if disabled, Holmes still builds factual grounded reports directly from sources.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = aiSynthesisConsent,
                                onCheckedChange = { aiSynthesisConsent = it },
                                modifier = Modifier.testTag("setup_ai_consent_switch"),
                            )
                        }
                    }
                }

                // Step 3: API Keys
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "3. API Credentials (Keystore Encrypted)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        OutlinedTextField(
                            value = geminiApiKey,
                            onValueChange = { geminiApiKey = it },
                            label = {
                                Text(
                                    if (aiSynthesisConsent && !firebaseAvailable) {
                                        "Gemini API Key (Required for AI)"
                                    } else {
                                        "Gemini API Key (Optional)"
                                    },
                                )
                            },
                            placeholder = { Text("Paste your Gemini API key") },
                            supportingText = {
                                Text("Used only for AI synthesis & photo vision when AI consent is enabled.")
                            },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Key, contentDescription = null)
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showGeminiKey = !showGeminiKey },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showGeminiKey) "Hide API key" else "Show API key",
                                    )
                                }
                            },
                            visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_gemini_key_input"),
                        )

                        OutlinedTextField(
                            value = hibpApiKey,
                            onValueChange = { hibpApiKey = it },
                            label = { Text("Have I Been Pwned API Key (Optional)") },
                            placeholder = { Text("Paste HIBP v3 key for email breach lookup") },
                            supportingText = {
                                Text("Required by haveibeenpwned.com for email lookups. Public breach catalogue & k-Anonymity passphrase check remain keyless.")
                            },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Security, contentDescription = null)
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showHibpKey = !showHibpKey },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = if (showHibpKey) Icons.Rounded.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showHibpKey) "Hide HIBP key" else "Show HIBP key",
                                    )
                                }
                            },
                            visualTransformation = if (showHibpKey) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_hibp_key_input"),
                        )

                        OutlinedTextField(
                            value = githubToken,
                            onValueChange = { githubToken = it },
                            label = { Text("GitHub Token (Optional)") },
                            placeholder = { Text("Paste GitHub PAT for private/secret alerts") },
                            supportingText = {
                                Text("Optional: unlocks private repo secret-scanning alert checks & 5,000 req/hr limit.")
                            },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Code, contentDescription = null)
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showGithubToken = !showGithubToken },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = if (showGithubToken) Icons.Rounded.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showGithubToken) "Hide token" else "Show token",
                                    )
                                }
                            },
                            visualTransformation = if (showGithubToken) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_github_token_input"),
                        )

                        OutlinedTextField(
                            value = updateRepo,
                            onValueChange = { updateRepo = it },
                            label = { Text("Update Repo (Optional, owner/repo)") },
                            placeholder = { Text("owner/holmes") },
                            supportingText = {
                                Text("Optional: GitHub repository checked automatically for newer Holmes releases.")
                            },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Public, contentDescription = null)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_update_repo_input"),
                        )
                    }
                }

                if (validationError != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = validationError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                Button(
                    onClick = {
                        val effectiveName = currentUser?.displayName?.takeIf { it.isNotBlank() }
                            ?: accountName.trim()
                        val effectiveEmail = currentUser?.email?.takeIf { it.isNotBlank() }
                            ?: accountEmail.trim()
                        val cleanGemini = geminiApiKey.trim()

                        when {
                            currentUser == null && effectiveName.isBlank() -> {
                                validationError = "Enter your display name or sign in with Google."
                            }
                            currentUser == null && !effectiveEmail.contains("@") -> {
                                validationError = "Enter a valid login email address."
                            }
                            aiSynthesisConsent && cleanGemini.isBlank() && !firebaseAvailable -> {
                                validationError = "Enter a Gemini API Key or turn off Gemini AI Synthesis above."
                            }
                            else -> {
                                validationError = null
                                onCompleteSetup(
                                    effectiveName,
                                    effectiveEmail,
                                    cleanGemini,
                                    githubToken.trim(),
                                    hibpApiKey.trim(),
                                    updateRepo.trim(),
                                    externalSearchConsent,
                                    aiSynthesisConsent,
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("setup_complete_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        text = "Save & Launch Holmes 2.0",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Stored encrypted locally in Keystore DataStore. Full wipe supported anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
