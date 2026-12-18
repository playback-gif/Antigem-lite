package com.antigem.lite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.antigem.lite.ui.AntiGemApp
import com.antigem.lite.ui.theme.AntiGemLiteTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AntiGemLiteTheme {
                AntiGemApp()
            }
        }
    }
}
