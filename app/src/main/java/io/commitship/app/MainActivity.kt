package io.commitship.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import io.commitship.app.data.ThemePreference
import io.commitship.app.security.BiometricAuthHelper
import io.commitship.app.ui.CommitShipApp
import io.commitship.app.ui.CommitShipViewModel
import io.commitship.app.ui.handleGitHubDeepLink
import io.commitship.app.ui.receiveSharedIntent
import io.commitship.app.ui.theme.CommitShipTheme

class MainActivity : FragmentActivity() {

    private val viewModel: CommitShipViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        dispatchIncomingIntent(intent)
        setContent {
            val uiState by viewModel.uiState.collectAsState()
            var biometricUnlocked by rememberSaveable { mutableStateOf(false) }
            var biometricError by rememberSaveable { mutableStateOf<String?>(null) }

            val biometricAvailable = remember(
                uiState.hasToken,
                uiState.safetyGuards.biometricLockEnabled,
            ) {
                if (uiState.hasToken && uiState.safetyGuards.biometricLockEnabled) {
                    BiometricAuthHelper.canAuthenticate(this)
                } else {
                    false
                }
            }

            val requiresLock = uiState.hasToken &&
                uiState.safetyGuards.biometricLockEnabled &&
                !biometricUnlocked &&
                biometricAvailable

            LaunchedEffect(requiresLock) {
                if (requiresLock) {
                    BiometricAuthHelper.authenticate(
                        activity = this@MainActivity,
                        onSuccess = {
                            biometricUnlocked = true
                            biometricError = null
                        },
                        onError = { msg -> biometricError = msg },
                    )
                }
            }

            val isDark = when (uiState.themePreference) {
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(isDark) {
                runCatching {
                    val style = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(
                        statusBarStyle = style,
                        navigationBarStyle = style,
                    )
                }
            }
            CommitShipTheme(themePreference = uiState.themePreference) {
                if (requiresLock) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Biometric lock",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(64.dp),
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "CommitShip Vault Locked",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = biometricError ?: "Authenticate with biometrics or device PIN to continue.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = {
                                    BiometricAuthHelper.authenticate(
                                        activity = this@MainActivity,
                                        onSuccess = {
                                            biometricUnlocked = true
                                            biometricError = null
                                        },
                                        onError = { msg -> biometricError = msg },
                                    )
                                },
                            ) {
                                Text("Unlock")
                            }
                        }
                    }
                } else {
                    CommitShipApp(
                        uiState = uiState,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingIntent(intent)
    }

    private fun dispatchIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        runCatching {
            when (incoming.action) {
                Intent.ACTION_VIEW -> {
                    val url = incoming.dataString
                    if (!url.isNullOrBlank()) {
                        viewModel.handleGitHubDeepLink(url)
                    }
                }
                Intent.ACTION_SEND -> {
                    val uri = IntentCompat.getParcelableExtra(incoming, Intent.EXTRA_STREAM, Uri::class.java)
                    val text = incoming.getStringExtra(Intent.EXTRA_TEXT)
                    val subject = incoming.getStringExtra(Intent.EXTRA_SUBJECT)
                    viewModel.receiveSharedIntent(
                        uris = listOfNotNull(uri),
                        sharedText = text,
                        subject = subject,
                    )
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    val uris = IntentCompat.getParcelableArrayListExtra(incoming, Intent.EXTRA_STREAM, Uri::class.java)
                        .orEmpty()
                    val text = incoming.getStringExtra(Intent.EXTRA_TEXT)
                    val subject = incoming.getStringExtra(Intent.EXTRA_SUBJECT)
                    viewModel.receiveSharedIntent(
                        uris = uris,
                        sharedText = text,
                        subject = subject,
                    )
                }
            }
        }
    }
}
