package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.attemptAutoSignIn
import com.example.auth.safeAuthStateFlow
import com.example.data.local.SetupPreferences
import com.example.security.configureAppCheck
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.SherlockMainScreen
import com.example.ui.theme.SherlockHolmesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            SherlockHolmesTheme {
                SherlockAppRoot()
            }
        }
    }
}

@Composable
private fun SherlockAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val setupPreferences = remember(context) { SetupPreferences(context) }
    val setupConfig by setupPreferences.config.collectAsStateWithLifecycle()
    val authFlow = remember(context) { safeAuthStateFlow(context) }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {},
            onUnauthenticated = {},
            scope = scope,
        )
    }

    when {
        !setupConfig.isLoaded -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        !setupConfig.setupCompleted -> {
            SetupScreen(
                initialConfig = setupConfig,
                currentUser = currentUser,
                onCompleteSetup = { name, email, geminiKey, githubToken, hibpKey, updateRepo, extConsent, aiConsent ->
                    setupPreferences.saveSetup(
                        accountName = name,
                        accountEmail = email,
                        geminiApiKey = geminiKey,
                        githubToken = githubToken,
                        hibpApiKey = hibpKey,
                        updateRepo = updateRepo,
                        externalSearchConsent = extConsent,
                        aiSynthesisConsent = aiConsent,
                    )
                },
            )
        }

        else -> {
            SherlockMainScreen(
                setupPreferences = setupPreferences,
                setupConfig = setupConfig,
                currentUser = currentUser,
                onOpenSetup = { setupPreferences.reopenSetup() },
                onResetSetup = { setupPreferences.clearAll() },
            )
        }
    }
}
