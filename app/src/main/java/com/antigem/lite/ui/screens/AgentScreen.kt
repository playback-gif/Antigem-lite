@file:OptIn(ExperimentalMaterial3Api::class)

package com.antigem.lite.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigem.lite.agent.AgentEngine
import com.antigem.lite.data.AgentSettings
import com.antigem.lite.data.ChatMessage
import com.antigem.lite.data.ChatRole
import com.antigem.lite.ui.theme.*

@Composable
fun AgentScreen(
    engine: AgentEngine,
    settings: AgentSettings
) {
    val messages by engine.messages.collectAsState()
    val isRunning by engine.isRunning.collectAsState()
    val statusText by engine.statusText.collectAsState()
    val pendingApproval by engine.pendingApproval.collectAsState()

    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(BgDark)) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Antigravity Agent",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = if (isRunning) statusText else "${settings.modelName} • Guard: ${if (settings.approvalGuard) "ON" else "OFF"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isRunning) AccentCyan else TextSecondary
                )
            }
            if (isRunning) {
                FilledTonalButton(
                    onClick = { engine.stop() },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = AccentRed.copy(alpha = 0.2f))
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop", tint = AccentRed)
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", color = AccentRed)
                }
            } else {
                IconButton(onClick = { engine.clearChat() }) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear chat", tint = TextSecondary)
                }
            }
        }

        // Messages list
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Ready to automate!", fontWeight = FontWeight.Bold, color = AccentCyan)
                            Text(
                                "Try asking:\n• Open google.com and search latest flagship phones\n• Create a hello.py script in workspace and inspect files\n• Check system info using terminal",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                            if (settings.apiKey.isBlank()) {
                                Text(
                                    "Tip: Add your Gemini or OpenRouter API Key in the Settings tab first.",
                                    color = AccentGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                ChatBubble(msg)
            }
        }

        // Approval Guard banner
        pendingApproval?.let { req ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Approval Required: ${req.toolName}",
                        color = AccentGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        req.argumentsSummary.take(400),
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { req.onDecision(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Approve")
                        }
                        OutlinedButton(onClick = { req.onDecision(false) }) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = AccentRed)
                            Spacer(Modifier.width(4.dp))
                            Text("Deny", color = AccentRed)
                        }
                    }
                }
            }
        }

        // Prompt input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Give the agent a task...", color = TextSecondary) },
                modifier = Modifier.weight(1f),
                maxLines = 4,
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = {
                    if (input.isNotBlank() && !isRunning) {
                        val prompt = input
                        input = ""
                        engine.sendUserMessage(prompt, settings)
                    }
                },
                enabled = !isRunning && input.isNotBlank()
            ) {
                Icon(Icons.Default.Send, contentDescription = "Send")
            }
        }
    }
}

@Composable
private fun ChatBubble(msg: ChatMessage) {
    val isUser = msg.role == ChatRole.USER
    val bg = when (msg.role) {
        ChatRole.USER -> AccentCyan.copy(alpha = 0.2f)
        ChatRole.ASSISTANT -> SurfaceDark
        ChatRole.TOOL -> SurfaceElevated
        ChatRole.SYSTEM -> AccentRed.copy(alpha = 0.16f)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bg)
                .padding(12.dp)
        ) {
            if (msg.role == ChatRole.TOOL) {
                Text(
                    text = "Tool: ${msg.toolName ?: "action"}",
                    color = AccentGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = msg.text,
                color = TextPrimary,
                fontSize = if (msg.role == ChatRole.TOOL) 12.sp else 14.sp,
                fontFamily = if (msg.role == ChatRole.TOOL) FontFamily.Monospace else FontFamily.Default
            )
        }
    }
}
