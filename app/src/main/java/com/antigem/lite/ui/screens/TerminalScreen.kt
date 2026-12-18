@file:OptIn(ExperimentalMaterial3Api::class)

package com.antigem.lite.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigem.lite.data.AgentSettings
import com.antigem.lite.terminal.ShellExecutor
import com.antigem.lite.ui.theme.*
import kotlinx.coroutines.launch

data class TerminalEntry(
    val command: String,
    val output: String,
    val exitCode: Int
)

@Composable
fun TerminalScreen(
    shell: ShellExecutor,
    settings: AgentSettings
) {
    val scope = rememberCoroutineScope()
    val entries = remember { mutableStateListOf<TerminalEntry>() }
    var command by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var cwd by remember { mutableStateOf(shell.currentDir.absolutePath) }
    val listState = rememberLazyListState()

    fun runCmd(cmd: String) {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty() || isBusy) return
        if (trimmed == "clear") {
            entries.clear()
            command = ""
            return
        }
        command = ""
        isBusy = true
        scope.launch {
            val res = shell.run(trimmed, useTermux = settings.useTermuxBridge)
            cwd = res.cwd
            entries.add(TerminalEntry(trimmed, res.output, res.exitCode))
            isBusy = false
            if (entries.isNotEmpty()) {
                listState.animateScrollToItem(entries.size - 1)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF060913))) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(12.dp)
        ) {
            Text(
                text = if (settings.useTermuxBridge) "Terminal (Termux Bridge Mode)" else "Local Shell Terminal",
                fontWeight = FontWeight.Bold,
                color = AccentGreen,
                fontSize = 15.sp
            )
            Text(
                text = cwd,
                color = TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
        }

        // Quick command chips
        val quickCmds = listOf("ls -la", "pwd", "uname -a", "df -h", "clear")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickCmds.forEach { qc ->
                AssistChip(
                    onClick = { runCmd(qc) },
                    label = { Text(qc, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
                )
            }
        }

        // Terminal output log
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (entries.isEmpty()) {
                item {
                    Text(
                        text = "AntiGem Lite Shell Ready.\nWorkspace: ${shell.workspaceDir.absolutePath}\nType a command below or enable Termux Bridge in Settings for Python/Node/FFmpeg.",
                        color = TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
            }
            items(entries) { e ->
                Column {
                    Text(
                        text = "$ ${e.command}",
                        color = AccentCyan,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = e.output,
                        color = if (e.exitCode == 0) TextPrimary else AccentRed,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Command input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                placeholder = { Text("Enter shell command...", fontFamily = FontFamily.Monospace) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { runCmd(command) })
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(onClick = { runCmd(command) }, enabled = !isBusy && command.isNotBlank()) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Run")
            }
        }
    }
}
