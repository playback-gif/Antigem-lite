package com.antigem.lite.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.antigem.lite.agent.AgentEngine
import com.antigem.lite.agent.LlmClient
import com.antigem.lite.browser.BrowserBridge
import com.antigem.lite.data.ChatStore
import com.antigem.lite.data.SettingsStore
import com.antigem.lite.terminal.ShellExecutor
import com.antigem.lite.ui.screens.AgentScreen
import com.antigem.lite.ui.screens.BrowserScreen
import com.antigem.lite.ui.screens.FilesScreen
import com.antigem.lite.ui.screens.SettingsScreen
import com.antigem.lite.ui.screens.TerminalScreen
import com.antigem.lite.ui.theme.BgDark
import com.antigem.lite.ui.theme.SurfaceDark

private enum class AppTab(val label: String, val icon: ImageVector) {
    AGENT("Agent", Icons.Default.SmartToy),
    BROWSER("Browser", Icons.Default.Language),
    TERMINAL("Terminal", Icons.Default.Terminal),
    FILES("Files", Icons.Default.Folder),
    SETTINGS("Settings", Icons.Default.Settings)
}

@Composable
fun AntiGemApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settingsStore = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(settingsStore.load()) }

    val shell = remember { ShellExecutor(context) }
    val browser = remember { BrowserBridge(context) }
    val chatStore = remember { ChatStore(context) }
    val llmClient = remember { LlmClient() }
    val engine = remember { AgentEngine(scope, llmClient, shell, browser, chatStore) }

    var activeTab by remember { mutableStateOf(AppTab.AGENT) }

    Scaffold(
        containerColor = BgDark,
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (activeTab) {
                AppTab.AGENT -> AgentScreen(engine = engine, settings = settings)
                AppTab.BROWSER -> BrowserScreen(bridge = browser)
                AppTab.TERMINAL -> TerminalScreen(shell = shell, settings = settings)
                AppTab.FILES -> FilesScreen(workspaceDir = shell.workspaceDir)
                AppTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    onSave = { updated ->
                        settings = updated
                        settingsStore.save(updated)
                    }
                )
            }
        }
    }
}
