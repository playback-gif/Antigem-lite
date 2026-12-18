@file:OptIn(ExperimentalMaterial3Api::class)

package com.antigem.lite.ui.screens

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigem.lite.ui.theme.*
import java.io.File

@Composable
fun FilesScreen(workspaceDir: File) {
    val context = LocalContext.current
    var files by remember { mutableStateOf(listWorkspace(workspaceDir)) }
    var selectedFile by remember { mutableStateOf<File?>(null) }
    var fileContent by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("note.txt") }

    fun refresh() {
        files = listWorkspace(workspaceDir)
    }

    Column(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Workspace Files", fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("${files.size} items • Tap to view or export", fontSize = 12.sp, color = TextSecondary)
            }
            Row {
                IconButton(onClick = { showNewDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "New file", tint = AccentCyan)
                }
                IconButton(onClick = { refresh() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TextSecondary)
                }
            }
        }

        statusBanner?.let { msg ->
            Text(
                text = msg,
                color = AccentGreen,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceElevated)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        if (selectedFile != null) {
            val f = selectedFile!!
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(f.name, fontWeight = FontWeight.Bold, color = AccentCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            f.writeText(fileContent)
                            statusBanner = "Saved ${f.name}"
                            refresh()
                        }) { Text("Save") }
                        OutlinedButton(onClick = { selectedFile = null }) { Text("Back") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = fileContent,
                    onValueChange = { fileContent = it },
                    modifier = Modifier.fillMaxSize(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (files.isEmpty()) {
                    item {
                        Text(
                            "No files yet. Tap + to create one or ask the Agent to generate scripts/files.",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
                items(files, key = { it.absolutePath }) { f ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (f.isFile) {
                                    selectedFile = f
                                    fileContent = runCatching { f.readText() }.getOrDefault("(binary file)")
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = AccentCyan)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.name, color = TextPrimary, fontWeight = FontWeight.Medium)
                                Text("${f.length()} bytes", color = TextSecondary, fontSize = 12.sp)
                            }
                            IconButton(onClick = {
                                statusBanner = exportToDownloads(context, f)
                            }) {
                                Icon(Icons.Default.Download, contentDescription = "Export to Downloads", tint = AccentGold)
                            }
                            IconButton(onClick = {
                                f.delete()
                                statusBanner = "Deleted ${f.name}"
                                refresh()
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AccentRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("New Workspace File") },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("Filename") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val safe = newFileName.trim().replace("/", "_")
                    if (safe.isNotEmpty()) {
                        val f = File(workspaceDir, safe)
                        if (!f.exists()) f.writeText("")
                        refresh()
                    }
                    showNewDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun listWorkspace(dir: File): List<File> {
    return dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
}

private fun exportToDownloads(context: Context, file: File): String {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AntiGemLite")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return "Export failed: could not open Downloads."
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            "Exported to Downloads/AntiGemLite/${file.name}"
        } else {
            val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "AntiGemLite").apply { mkdirs() }
            val dest = File(outDir, file.name)
            file.copyTo(dest, overwrite = true)
            "Exported to ${dest.absolutePath}"
        }
    } catch (e: Exception) {
        "Export failed: ${e.message}"
    }
}
