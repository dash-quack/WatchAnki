package com.watchanki.mobile.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.watchanki.mobile.ankidroid.AnkiDroidBridge
import com.watchanki.mobile.ankidroid.FlashCardsContract
import com.watchanki.mobile.sync.MobileWearSyncManager
import kotlinx.coroutines.launch

class CompanionMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4F9CF9),
                    secondary = Color(0xFF22C55E),
                    background = Color(0xFF0A0C10),
                    surface = Color(0xFF141619),
                ),
            ) {
                CompanionHomeScreen()
            }
        }
    }
}

@Composable
private fun CompanionHomeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bridge = remember { AnkiDroidBridge(context) }
    val syncManager = remember { MobileWearSyncManager(context, bridge) }

    var connectedWatchNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var ankiPermissionGranted by remember { mutableStateOf(bridge.hasApiPermission()) }
    var mediaTreeUri by remember { mutableStateOf(MobileWearSyncManager.loadMediaTreeUri(context)) }
    var autoPush by remember { mutableStateOf(MobileWearSyncManager.isAutoPushEnabled(context)) }

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var customSyncUrl by remember { mutableStateOf("") }
    var authStatus by remember { mutableStateOf<String?>(null) }
    var bridgeStatus by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        ankiPermissionGranted = granted
    }

    val mediaFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            mediaTreeUri = uri
            MobileWearSyncManager.saveMediaTreeUri(context, uri)
        }
    }

    fun refreshWatches() {
        scope.launch {
            connectedWatchNames = syncManager.getConnectedWatches().map { it.displayName }
        }
    }

    LaunchedEffect(Unit) { refreshWatches() }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "WatchAnki Companion",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            // Card 1: Watch Connection Status
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Galaxy Watch 6 Connection",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (connectedWatchNames.isEmpty()) {
                            "No watch connected via Wear OS Data Layer."
                        } else {
                            "Connected: ${connectedWatchNames.joinToString(", ")}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = ::refreshWatches) {
                        Text("Refresh Connection")
                    }
                }
            }

            // Card 2: Standalone Watch Sign-In Helper
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Standalone Watch Sign-In Helper",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Open Sign-In on your watch, then send your AnkiWeb or self-hosted server credentials securely over Bluetooth.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Email / Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = customSyncUrl,
                        onValueChange = { customSyncUrl = it },
                        label = { Text("Custom Sync Server URL (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                authStatus = "Sending…"
                                syncManager.sendStandaloneCredentials(username, password, customSyncUrl)
                                    .onSuccess { count -> authStatus = "Sent to $count watch(es)." }
                                    .onFailure { err -> authStatus = err.message ?: "Send failed" }
                            }
                        },
                        enabled = username.isNotBlank() && password.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Send to Watch")
                    }
                    authStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }

            // Card 3: AnkiDroid Bridge (100% AnkiWeb ToS-compliant sync)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "AnkiDroid Bridge",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            !bridge.isAnkiDroidInstalled() -> "AnkiDroid is not installed on this phone."
                            ankiPermissionGranted -> "AnkiDroid API permission granted."
                            else -> "Permission needed to read due cards and record reviews."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (bridge.isAnkiDroidInstalled() && !ankiPermissionGranted) {
                        OutlinedButton(
                            onClick = { permissionLauncher.launch(FlashCardsContract.READ_WRITE_PERMISSION) },
                        ) {
                            Text("Grant AnkiDroid Permission")
                        }
                    }

                    OutlinedButton(
                        onClick = { mediaFolderLauncher.launch(null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (mediaTreeUri == null) "Pick collection.media Folder" else "Change Media Folder",
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Auto-push on watch request", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = autoPush,
                            onCheckedChange = {
                                autoPush = it
                                MobileWearSyncManager.setAutoPush(context, it)
                            },
                        )
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                bridgeStatus = "Pushing…"
                                syncManager.pushDecksAndQueue(mediaTreeUri)
                                    .onSuccess { msg -> bridgeStatus = msg }
                                    .onFailure { err -> bridgeStatus = err.message ?: "Push failed" }
                            }
                        },
                        enabled = ankiPermissionGranted,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Push Due Cards Now")
                    }
                    bridgeStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
