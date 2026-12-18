@file:OptIn(ExperimentalMaterial3Api::class)

package com.antigem.lite.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigem.lite.BuildConfig
import com.antigem.lite.data.AgentSettings
import com.antigem.lite.data.ProviderMode
import com.antigem.lite.data.ReleaseInfo
import com.antigem.lite.data.UpdateChecker
import com.antigem.lite.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: AgentSettings,
    onSave: (AgentSettings) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember(settings) { mutableStateOf(settings.providerMode) }
    var apiKey by remember(settings) { mutableStateOf(settings.apiKey) }
    var baseUrl by remember(settings) { mutableStateOf(settings.baseUrl) }
    var modelName by remember(settings) { mutableStateOf(settings.modelName) }
    var approvalGuard by remember(settings) { mutableStateOf(settings.approvalGuard) }
    var maxSteps by remember(settings) { mutableStateOf(settings.maxSteps.toFloat()) }
    var useTermux by remember(settings) { mutableStateOf(settings.useTermuxBridge) }
    var githubRepo by remember(settings) { mutableStateOf(settings.githubRepo) }

    var showKey by remember { mutableStateOf(false) }
    var savedMsg by remember { mutableStateOf<String?>(null) }
    var releaseInfo by remember { mutableStateOf<ReleaseInfo?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Dynamic AI & App Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text("Change provider, URL, or model ID anytime without rebuilding the APK.", color = TextSecondary, fontSize = 12.sp)

        // Provider selector
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProviderMode.entries.forEach { pm ->
                FilterChip(
                    selected = mode == pm,
                    onClick = {
                        mode = pm
                        if (pm == ProviderMode.GEMINI && baseUrl.contains("openrouter")) {
                            baseUrl = "https://generativelanguage.googleapis.com"
                            modelName = "gemini-2.5-flash"
                        } else if (pm == ProviderMode.OPENAI_COMPAT && baseUrl.contains("googleapis")) {
                            baseUrl = "https://openrouter.ai/api/v1"
                            modelName = "google/gemini-2.5-flash"
                        }
                    },
                    label = { Text(pm.label) }
                )
            }
        }

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }) {
                    Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("API Base URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = modelName,
            onValueChange = { modelName = it },
            label = { Text("Model Name (e.g. gemini-2.5-flash)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider(color = SurfaceElevated)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Approval Guard", color = TextPrimary, fontWeight = FontWeight.Medium)
                Text("Ask before shell commands, file writes, or browser clicks", color = TextSecondary, fontSize = 12.sp)
            }
            Switch(checked = approvalGuard, onCheckedChange = { approvalGuard = it })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Termux Bridge", color = TextPrimary, fontWeight = FontWeight.Medium)
                Text("Route terminal commands to Termux (Python/FFmpeg/Node)", color = TextSecondary, fontSize = 12.sp)
            }
            Switch(checked = useTermux, onCheckedChange = { useTermux = it })
        }

        Column {
            Text("Max Agent Steps per Task: ${maxSteps.toInt()}", color = TextPrimary, fontSize = 13.sp)
            Slider(
                value = maxSteps,
                onValueChange = { maxSteps = it },
                valueRange = 3f..20f,
                steps = 16
            )
        }

        HorizontalDivider(color = SurfaceElevated)

        OutlinedTextField(
            value = githubRepo,
            onValueChange = { githubRepo = it },
            label = { Text("GitHub Repo for Updates (username/repo)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    onSave(
                        settings.copy(
                            providerMode = mode,
                            apiKey = apiKey,
                            baseUrl = baseUrl,
                            modelName = modelName,
                            approvalGuard = approvalGuard,
                            maxSteps = maxSteps.toInt(),
                            useTermuxBridge = useTermux,
                            githubRepo = githubRepo
                        )
                    )
                    savedMsg = "Settings saved!"
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Save Settings")
            }

            OutlinedButton(
                onClick = {
                    checkingUpdate = true
                    scope.launch {
                        releaseInfo = UpdateChecker.checkLatestRelease(githubRepo)
                        checkingUpdate = false
                    }
                },
                enabled = !checkingUpdate
            ) {
                Icon(Icons.Default.Update, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(if (checkingUpdate) "Checking..." else "Check Updates")
            }
        }

        savedMsg?.let { Text(it, color = AccentGreen, fontSize = 12.sp) }

        releaseInfo?.let { info ->
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(info.message, color = if (info.isNewer) AccentGold else TextPrimary, fontWeight = FontWeight.Medium)
                    val target = info.apkDownloadUrl ?: info.htmlUrl
                    if (info.isNewer && target.isNotBlank()) {
                        Button(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                        }) {
                            Text("Download ${info.tagName} APK")
                        }
                    }
                }
            }
        }

        Text(
            "AntiGem Lite v${BuildConfig.VERSION_NAME}",
            color = TextSecondary,
            fontSize = 11.sp
        )
    }
}
