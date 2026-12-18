@file:OptIn(ExperimentalMaterial3Api::class)

package com.antigem.lite.ui.screens

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.antigem.lite.browser.BrowserBridge
import com.antigem.lite.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun BrowserScreen(bridge: BrowserBridge) {
    val state by bridge.state.collectAsState()
    var urlInput by remember(state.url) { mutableStateOf(state.url) }
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().background(BgDark)) {
        // Address & controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { bridge.goBack() }, enabled = state.canGoBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            IconButton(onClick = { bridge.goForward() }, enabled = state.canGoForward) {
                Icon(Icons.Default.ArrowForward, contentDescription = "Forward", tint = TextPrimary)
            }
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = { scope.launch { bridge.openUrl(urlInput) } }
                )
            )
            IconButton(onClick = { bridge.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = TextPrimary)
            }
            IconButton(onClick = { bridge.setDesktopMode(!state.desktopMode) }) {
                Icon(
                    imageVector = if (state.desktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                    contentDescription = "Toggle Desktop Mode",
                    tint = if (state.desktopMode) AccentCyan else TextSecondary
                )
            }
        }

        if (state.isLoading && state.progress in 1..99) {
            LinearProgressIndicator(
                progress = { state.progress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = AccentCyan
            )
        }

        // Live persistent WebView (supports manual login & saved cookies)
        AndroidView(
            factory = {
                val wv = bridge.webView
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
    }
}
